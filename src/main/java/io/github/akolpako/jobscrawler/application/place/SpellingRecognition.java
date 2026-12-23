package io.github.akolpako.jobscrawler.application.place;

import io.github.akolpako.jobscrawler.application.place.Recognition.Rule;
import io.github.akolpako.jobscrawler.application.port.in.place.RecognizeSpellingsUseCase;
import io.github.akolpako.jobscrawler.application.port.out.place.PlaceRepository;
import io.github.akolpako.jobscrawler.domain.place.AliasState.AliasKind;
import io.github.akolpako.jobscrawler.domain.place.KnownRegion;
import io.github.akolpako.jobscrawler.domain.place.PlaceAlias;
import io.github.akolpako.jobscrawler.domain.place.PlaceKey;
import io.github.akolpako.jobscrawler.domain.place.PlaceKind;
import io.github.akolpako.jobscrawler.domain.place.PlaceStep;
import io.github.akolpako.jobscrawler.domain.place.PlaceTree;
import io.github.akolpako.jobscrawler.domain.place.Town;
import io.github.akolpako.jobscrawler.domain.shared.Actor;
import java.time.Clock;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Marks the waiting spellings the {@link PlaceRecognizer} finds a place for; the rest wait for the agent. The
 * places and the state of the directory are read once for all spellings of a call. It never fails its caller: what it
 * could not mark waits as before.
 */
public final class SpellingRecognition implements RecognizeSpellingsUseCase {

    private static final Logger log = LoggerFactory.getLogger(SpellingRecognition.class);

    private final PlaceRepository places;
    private final TownFileService towns;
    private final SourceCountries ofSites;
    private final Clock clock;
    private final SpellingMarks marks;
    private final PlacePaths paths;
    private final KnownPlaces known;

    public SpellingRecognition(PlaceStores stores, TownFileService towns, SourceCountries ofSites, Clock clock) {
        this.places = stores.places();
        this.towns = towns;
        this.ofSites = ofSites;
        this.clock = clock;
        this.marks = new SpellingMarks(places, stores.vacancies(), clock);
        this.paths = new PlacePaths(places, marks, towns, clock);
        this.known = new KnownPlaces(places, stores.sources());
    }

    @Override
    public void recognizeWaiting() {
        try {
            Instant now = clock.instant();
            int marked = marked(places.findAliasesByKind(Set.of(AliasKind.PENDING)).stream()
                            .filter(alias -> SpellingMarks.undecided(alias, now))
                            .collect(Collectors.toMap(PlaceAlias::key, PlaceAlias::raw)))
                    .size();
            if (marked > 0) {
                log.info("Waiting spellings of places recognised by the directory: {}", marked);
            }
        } catch (RuntimeException e) {
            log.warn("The waiting spellings of places were not recognised", e);
        }
    }

    /**
     * Marks those of the waiting spellings whose place is found.
     *
     * @param rawByKey the spellings as the sites write them, by their keys
     * @return the places of the marked ones by their keys
     */
    Map<String, List<String>> recognize(Map<String, String> rawByKey) {
        try {
            return marked(rawByKey);
        } catch (RuntimeException e) {
            log.warn("New spellings of places were not recognised", e);
            return Map.of();
        }
    }

    private Map<String, List<String>> marked(Map<String, String> rawByKey) {
        if (rawByKey.isEmpty()) {
            return Map.of();
        }
        PlaceTree tree = new PlaceTree(places.findAll(), List.of());
        PlaceDirectory directory = new PlaceDirectory(towns.repository());
        PlaceRecognizer recognizer = new PlaceRecognizer(directory);
        Set<String> countries = known.searchCountries(ofSites, tree);
        Map<String, List<PlaceStep>> found = new LinkedHashMap<>();
        rawByKey.forEach((key, raw) -> {
            if (recognizer.recognize(raw, countries) instanceof Recognition.Found(DirectoryPlace place, Rule rule)
                    && storedNowhereElse(place, tree)
                    && foundByItsName(place, directory)) {
                log.debug("Spelling {} is {} by the rule {}", raw, place.name(), rule);
                found.put(key, place.path());
            }
        });
        if (found.isEmpty()) {
            return Map.of();
        }
        Map<String, List<String>> located = new LinkedHashMap<>();
        paths.placesByKey(found, Actor.SYSTEM).forEach((key, placeId) -> {
            if (marks.markWaiting(key, placeId)) {
                located.put(key, List.of(placeId));
            }
        });
        return located;
    }

    /**
     * Whether no city or district of the town's name is stored in its country under another parent: the user keeps
     * the town elsewhere, and a second one is not made.
     */
    private static boolean storedNowhereElse(DirectoryPlace found, PlaceTree tree) {
        if (!(found instanceof DirectoryPlace.OfTown(Town town, KnownRegion region))) {
            return true;
        }
        String parentCode = region == null ? town.country() : region.code();
        return tree.places().stream()
                .filter(place -> place.kind() == PlaceKind.CITY || place.kind() == PlaceKind.DISTRICT)
                .filter(place -> town.keys().contains(place.nameKey()))
                .map(tree::path)
                .filter(path -> town.country().equals(path.getLast().code()))
                .allMatch(path -> path.getFirst().kind() == PlaceKind.CITY
                        && path.size() > 1
                        && parentCode.equals(path.get(1).code()));
    }

    /** Whether the town's own name leads back to it: a path names a town, and the largest of its name is taken. */
    private static boolean foundByItsName(DirectoryPlace found, PlaceDirectory directory) {
        return !(found instanceof DirectoryPlace.OfTown(Town town, KnownRegion region))
                || PlaceKey.of(town.name())
                        .flatMap(name -> directory.town(town.country(), town.region(), name))
                        .filter(named -> !named.id().equals(town.id()))
                        .isEmpty();
    }
}
