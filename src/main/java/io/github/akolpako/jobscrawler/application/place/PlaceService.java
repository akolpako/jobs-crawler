package io.github.akolpako.jobscrawler.application.place;

import io.github.akolpako.jobscrawler.application.port.in.place.ManagePlacesUseCase;
import io.github.akolpako.jobscrawler.application.port.in.place.PlaceAnswer;
import io.github.akolpako.jobscrawler.application.port.in.place.PlaceEdit;
import io.github.akolpako.jobscrawler.application.port.in.place.PlaceEntry;
import io.github.akolpako.jobscrawler.application.port.in.place.PlaceOverview;
import io.github.akolpako.jobscrawler.application.port.in.place.QueryPlacesUseCase;
import io.github.akolpako.jobscrawler.application.port.in.place.SpellingEntry;
import io.github.akolpako.jobscrawler.application.port.in.place.UnknownPlaceException;
import io.github.akolpako.jobscrawler.application.port.out.place.DuplicatePlaceException;
import io.github.akolpako.jobscrawler.application.port.out.place.PlaceRepository;
import io.github.akolpako.jobscrawler.application.port.out.shared.ConcurrentUpdateException;
import io.github.akolpako.jobscrawler.application.port.out.shared.StoreRefusal;
import io.github.akolpako.jobscrawler.application.port.out.vacancy.VacancyRepository;
import io.github.akolpako.jobscrawler.domain.place.AliasState;
import io.github.akolpako.jobscrawler.domain.place.AliasState.AliasKind;
import io.github.akolpako.jobscrawler.domain.place.Place;
import io.github.akolpako.jobscrawler.domain.place.PlaceAlias;
import io.github.akolpako.jobscrawler.domain.place.PlaceHolds;
import io.github.akolpako.jobscrawler.domain.place.PlaceKind;
import io.github.akolpako.jobscrawler.domain.place.PlaceRefusal;
import io.github.akolpako.jobscrawler.domain.place.PlaceStep;
import io.github.akolpako.jobscrawler.domain.place.TownFile;
import io.github.akolpako.jobscrawler.domain.shared.Actor;
import io.github.akolpako.jobscrawler.domain.shared.IllegalTransitionException;
import io.github.akolpako.jobscrawler.domain.shared.InvalidValueException;
import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.jspecify.annotations.Nullable;

/** Shows the places and their spellings, and takes the marks and corrections of the agent and the user. */
public class PlaceService implements QueryPlacesUseCase, ManagePlacesUseCase {

    private final PlaceStores stores;
    private final PlaceRepository places;
    private final VacancyRepository vacancies;
    private final TownFileService towns;
    private final SourceNames names;
    private final Clock clock;
    private final SpellingMarks marks;
    private final PlacePaths paths;
    private final PlaceMerge merges;

    public PlaceService(PlaceStores stores, TownFileService towns, SourceNames names, Clock clock) {
        this.stores = stores;
        this.places = stores.places();
        this.vacancies = stores.vacancies();
        this.towns = towns;
        this.names = names;
        this.clock = clock;
        this.marks = new SpellingMarks(places, vacancies, clock);
        this.paths = new PlacePaths(places, marks, towns, clock);
        this.merges = new PlaceMerge(places, marks, stores.sources());
    }

    @Override
    public PlaceOverview overview() {
        List<PlaceAlias> spellings = places.findAliasesByKind(Set.of(AliasKind.RESOLVED));
        PlaceHolders holders = PlaceHolders.read(stores, names);
        Map<String, TownFile> files = towns.repository().findFiles().stream()
                .collect(Collectors.toMap(TownFile::country, Function.identity()));
        Instant now = clock.instant();
        List<PlaceEntry> entries = holders.tree().places().stream()
                .map(place -> new PlaceEntry(
                        place,
                        spellings.stream()
                                .filter(spelling -> spelling.state().placeIds().contains(place.id()))
                                .toList(),
                        holders.of(place),
                        townsOf(place, files, now)))
                .toList();
        return new PlaceOverview(entries);
    }

    @Override
    public List<SpellingEntry> unresolved() {
        return entriesOf(places.findAliasesLeftToUser());
    }

    @Override
    public List<SpellingEntry> withoutPlace() {
        return entriesOf(places.findAliasesByKind(Set.of(AliasKind.NO_PLACE)));
    }

    private List<SpellingEntry> entriesOf(List<PlaceAlias> spellings) {
        Map<String, Long> counts = vacancies.countByPlaceKeys(
                spellings.stream().map(PlaceAlias::key).toList());
        return spellings.stream()
                .map(spelling -> new SpellingEntry(
                        spelling,
                        counts.getOrDefault(spelling.key(), 0L),
                        vacancies.findLatestByPlaceKey(spelling.key()).orElse(null)))
                .toList();
    }

    @Override
    public PlaceAlias resolve(String key, PlaceAnswer answer, Actor by) {
        AliasState state = switch (answer) {
            case PlaceAnswer.Located located -> new AliasState.Resolved(paths.placesOf(located.paths(), by));
            case PlaceAnswer.Remote _ -> new AliasState.Remote();
            case PlaceAnswer.Unsure _ -> new AliasState.Unsure();
            case PlaceAnswer.Ambiguous _ -> new AliasState.Ambiguous();
            case PlaceAnswer.NoPlace _ -> new AliasState.NoPlace();
        };
        return marks.mark(key, state, by);
    }

    @Override
    public Place create(List<PlaceStep> path, Actor by) {
        if (path.isEmpty()) {
            throw new InvalidValueException(PlaceRefusal.EMPTY_PATH.with());
        }
        return find(paths.placesOf(List.of(path), by).getFirst());
    }

    /**
     * A city renamed or moved to the name of its region takes over the region's spellings, as a new one does. A city
     * and the region of its name are renamed together: both are checked before either is written.
     */
    @Override
    public Place edit(String id, PlaceEdit edit, long version) {
        Place place = find(id).stored(id, version);
        if (place.kind() == PlaceKind.COUNTRY) {
            throw new InvalidValueException(PlaceRefusal.COUNTRY_FIXED.with());
        }
        String parentId = edit.parentId() == null ? place.parentId() : edit.parentId();
        Place parent = find(Objects.requireNonNull(parentId, "a place other than a country has a parent"));
        Place edited = place.edited(edit.name(), parent);
        Place next = edit.distinct() ? edited.distinct() : edited;
        String name = edit.name();
        Optional<Place> namesake = name == null ? Optional.empty() : namesakeOf(place);
        Optional<Place> renamed = namesake.map(other -> other.edited(
                name, find(Objects.requireNonNull(other.parentId(), "a place other than a country has a parent"))));
        requireFree(next);
        renamed.ifPresent(PlaceService.this::requireFree);
        Place stored = places.update(next);
        renamed.ifPresent(places::update);
        if (parent.kind() == PlaceKind.REGION
                && stored.kind() == PlaceKind.CITY
                && parent.nameKey().equals(stored.nameKey())) {
            marks.replacePlace(Objects.requireNonNull(parent.id(), "a stored place has an id"), id);
        }
        return stored;
    }

    @Override
    public void delete(String id, long version) {
        Place place = find(id);
        if (!Objects.equals(place.version(), version)) {
            throw new ConcurrentUpdateException(StoreRefusal.PLACE_CHANGED.with(place.name()));
        }
        PlaceHolders holders = PlaceHolders.read(stores, names);
        PlaceHolds holds = holders.of(place);
        if (!holds.free()) {
            throw new IllegalTransitionException(holds.refusal(place.name()));
        }
        places.delete(place);
        holders.regionOf(place).ifPresent(places::delete);
        String code = place.code();
        if (place.kind() == PlaceKind.COUNTRY && code != null) {
            towns.forget(code);
        }
    }

    @Override
    public Place merge(String keepId, String mergedId) {
        return merges.merge(keepId, mergedId);
    }

    @Override
    public PlaceAlias unmark(String key) {
        return marks.mark(key, new AliasState.Pending(), Actor.USER);
    }

    private Place find(String id) {
        return places.findById(id).orElseThrow(() -> new UnknownPlaceException(id));
    }

    /** The region a city is named like, or the city a region is named like: one line, renamed together. */
    private Optional<Place> namesakeOf(Place place) {
        PlaceHolders holders = PlaceHolders.read(stores, names);
        if (place.kind() == PlaceKind.CITY) {
            return holders.regionOf(place);
        }
        if (place.kind() != PlaceKind.REGION) {
            return Optional.empty();
        }
        return holders.tree().cityNamedLike(place);
    }

    /**
     * Stricter than the store, which keeps a name unique per kind only: a place takes no name another place of any
     * kind has where it stands, so an edit never puts a city beside a region of its name, where it would be a second
     * city of that name next to the region's own.
     *
     * @throws DuplicatePlaceException when another place has the code or the name of {@code place} where it stands
     */
    private void requireFree(Place place) {
        String code = place.code();
        boolean taken = places.findAll().stream()
                .filter(other -> !Objects.equals(other.id(), place.id()))
                .anyMatch(other -> code != null && code.equals(other.code())
                        || Objects.equals(other.parentId(), place.parentId())
                                && other.nameKey().equals(place.nameKey()));
        if (taken) {
            throw new DuplicatePlaceException(place.name());
        }
    }

    /** Where the file of a country's towns stands; one never asked for counts as not downloaded. */
    private static TownFile.@Nullable State townsOf(Place place, Map<String, TownFile> files, Instant now) {
        String code = place.code();
        if (place.kind() != PlaceKind.COUNTRY || code == null) {
            return null;
        }
        TownFile file = files.get(code);
        return file == null
                ? new TownFile.State.Failed(place.createdAt(), "they have not been asked for yet")
                : file.seen(now);
    }
}
