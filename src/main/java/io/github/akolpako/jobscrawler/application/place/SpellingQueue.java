package io.github.akolpako.jobscrawler.application.place;

import io.github.akolpako.jobscrawler.application.port.in.place.CountSpellingsUseCase;
import io.github.akolpako.jobscrawler.application.port.in.place.PlaceAnswer;
import io.github.akolpako.jobscrawler.application.port.in.place.PlaceCandidate;
import io.github.akolpako.jobscrawler.application.port.in.place.SpellingAnswer;
import io.github.akolpako.jobscrawler.application.port.in.place.SpellingBatch;
import io.github.akolpako.jobscrawler.application.port.in.place.SpellingOutcome;
import io.github.akolpako.jobscrawler.application.port.in.place.SpellingTask;
import io.github.akolpako.jobscrawler.application.port.out.place.PlaceRepository;
import io.github.akolpako.jobscrawler.application.port.out.shared.ConcurrentUpdateException;
import io.github.akolpako.jobscrawler.application.port.out.vacancy.VacancyRepository;
import io.github.akolpako.jobscrawler.domain.place.AliasState;
import io.github.akolpako.jobscrawler.domain.place.AliasState.AliasKind;
import io.github.akolpako.jobscrawler.domain.place.CountrySpelling;
import io.github.akolpako.jobscrawler.domain.place.Place;
import io.github.akolpako.jobscrawler.domain.place.PlaceAlias;
import io.github.akolpako.jobscrawler.domain.place.PlaceKind;
import io.github.akolpako.jobscrawler.domain.place.PlaceStep;
import io.github.akolpako.jobscrawler.domain.place.PlaceTree;
import io.github.akolpako.jobscrawler.domain.place.SpellingLease;
import io.github.akolpako.jobscrawler.domain.shared.Actor;
import io.github.akolpako.jobscrawler.domain.shared.InvalidValueException;
import io.github.akolpako.jobscrawler.domain.vacancy.Vacancy;
import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.TreeSet;

/**
 * The spellings waiting for the filter agent, handed out in its batches. A spelling is leased like a vacancy, with
 * its version, so that two batches on any instances never get one spelling; one the batch does not answer is free
 * again when the lease runs out. Only spellings of vacancies compared for duplicates are handed out, the most named
 * first.
 */
public final class SpellingQueue implements CountSpellingsUseCase {

    private static final Set<String> ISO_COUNTRIES = Set.of(Locale.getISOCountries());

    private static final String NAMES_MORE = """
            "%s" names more than a country, so the country %s alone is not its place. Answer the place itself, as a \
            path from its own country down: [{kind: country, code}, {kind: region, code, name}, {kind: city, name}]. \
            Its country may be another than %s. Words about remote work or several places beside a country do not \
            stand in its way. If you are not sure where it is, answer unsure: true.""";

    private static final String OTHER_COUNTRY = """
            "%s" does not name the country %s. Answer the country it names, [{kind: country, code}], or \
            unsure: true.""";

    private static final String COUNTRY_LEFT_OUT = """
            "%s" names more than the country %s. When it names several countries, answer one path for each; when one \
            of the names is a region or a town, answer that place, as a path from its own country down. If you are \
            not sure, answer unsure: true.""";

    private final PlaceRepository places;
    private final VacancyRepository vacancies;
    private final TownFileService towns;
    private final SourceCountries ofSites;
    private final Clock clock;
    private final SpellingMarks marks;
    private final PlacePaths paths;
    private final KnownPlaces known;

    public SpellingQueue(PlaceStores stores, TownFileService towns, SourceCountries ofSites, Clock clock) {
        this.places = stores.places();
        this.vacancies = stores.vacancies();
        this.towns = towns;
        this.ofSites = ofSites;
        this.clock = clock;
        this.marks = new SpellingMarks(places, vacancies, clock);
        this.paths = new PlacePaths(places, marks, towns, clock);
        this.known = new KnownPlaces(places, stores.sources());
    }

    /** Leases up to {@code limit} free spellings to the batch of {@code lease}, with the places to look among. */
    public SpellingBatch lease(SpellingLease lease, int limit) {
        return lease(lease, limit, Set.of());
    }

    /**
     * Leases free spellings as {@link #lease(SpellingLease, int)} does, passing over the keys of {@code exclude}: the
     * server's own run leaves out those it gave up on.
     */
    public SpellingBatch lease(SpellingLease lease, int limit, Set<String> exclude) {
        Instant now = clock.instant();
        List<PlaceAlias> free = places.findAliasesByKind(Set.of(AliasKind.PENDING)).stream()
                .filter(alias -> alias.free(now) && !exclude.contains(alias.key()))
                .toList();
        Map<String, Long> counts = vacancies.countComparedByPlaceKeys(
                free.stream().map(PlaceAlias::key).toList());
        List<PlaceAlias> mostNamed = free.stream()
                .filter(alias -> counts.containsKey(alias.key()))
                .sorted(Comparator.comparing((PlaceAlias alias) -> counts.getOrDefault(alias.key(), 0L))
                        .reversed()
                        .thenComparing(PlaceAlias::key))
                .toList();
        if (mostNamed.isEmpty()) {
            return SpellingBatch.NONE;
        }
        SpellingCandidates candidates = candidates();
        List<SpellingTask> taken = new ArrayList<>();
        for (PlaceAlias alias : mostNamed) {
            if (taken.size() == limit) {
                break;
            }
            Vacancy example =
                    vacancies.findLatestComparedByPlaceKey(alias.key()).orElse(null);
            if (example == null) {
                continue;
            }
            List<PlaceCandidate> ofSpelling = candidates.of(alias.raw());
            try {
                taken.add(new SpellingTask(
                        places.updateAlias(alias.lease(lease, now)),
                        counts.getOrDefault(alias.key(), 0L),
                        example,
                        ofSpelling));
            } catch (ConcurrentUpdateException e) {
                // Another batch took it, or it was marked meanwhile: not this batch's.
            }
        }
        return new SpellingBatch(taken, known.of(taken));
    }

    private SpellingCandidates candidates() {
        PlaceTree tree = new PlaceTree(places.findAll(), List.of());
        return new SpellingCandidates(
                tree, new PlaceDirectory(towns.repository()), known.searchCountries(ofSites, tree));
    }

    /** Whether batch {@code batchId} holds a spelling whose lease has not run out. */
    public boolean holds(String batchId) {
        Instant now = clock.instant();
        return places.findAliasesByKind(Set.of(AliasKind.PENDING)).stream()
                .anyMatch(alias -> alias.leasedTo(batchId, now));
    }

    /** Frees the spellings batch {@code batchId} holds, so they do not wait for its lease to run out. */
    public void release(String batchId) {
        releaseExcept(batchId, Set.of());
    }

    /**
     * Frees the spellings batch {@code batchId} holds besides those in {@code answered}: a spelling whose answer was
     * refused stays with the batch, so that it is not handed out again at once to the agent that answers it wrong.
     *
     * @return keys of the spellings freed
     */
    public List<String> releaseExcept(String batchId, Set<String> answered) {
        Instant now = clock.instant();
        List<String> freed = new ArrayList<>();
        for (PlaceAlias alias : places.findAliasesByKind(Set.of(AliasKind.PENDING))) {
            if (!alias.leasedTo(batchId, now) || answered.contains(alias.key())) {
                continue;
            }
            try {
                places.updateAlias(alias.released(batchId, now));
                freed.add(alias.key());
            } catch (ConcurrentUpdateException e) {
                // Marked meanwhile: no longer the batch's.
            }
        }
        return freed;
    }

    /**
     * Marks the spellings the batch holds as answered; an answer that cannot be taken is refused with its reason. A
     * country is taken only for a spelling that names it and nothing else; the user may choose it for any spelling.
     */
    public List<SpellingOutcome> answer(String batchId, List<SpellingAnswer> answers) {
        Set<String> seen = new HashSet<>();
        List<SpellingOutcome> outcomes = new ArrayList<>();
        for (SpellingAnswer answer : answers) {
            String key = answer.key();
            outcomes.add(
                    seen.add(key)
                            ? take(batchId, answer)
                            : new SpellingOutcome.Refused(
                                    key, "Answered more than once in the call; the first answer counts"));
        }
        return outcomes;
    }

    /** Spellings waiting for the agent, those leased to a batch included. */
    @Override
    public long waitingForAgent() {
        List<String> keys = places.findAliasesByKind(Set.of(AliasKind.PENDING)).stream()
                .map(PlaceAlias::key)
                .toList();
        return vacancies.countComparedByPlaceKeys(keys).size();
    }

    private SpellingOutcome take(String batchId, SpellingAnswer answer) {
        String key = answer.key();
        PlaceAlias held = places.findAlias(key).orElse(null);
        if (held != null && held.by() == Actor.AGENT && held.state().kind() != AliasKind.PENDING) {
            return new SpellingOutcome.AlreadyAnswered(key);
        }
        if (held == null || !held.leasedTo(batchId, clock.instant())) {
            return new SpellingOutcome.NotHeld(key);
        }
        Optional<String> wrongCountry = wrongCountry(held.raw(), answer.answer());
        if (wrongCountry.isPresent()) {
            return new SpellingOutcome.Refused(key, wrongCountry.get());
        }
        AliasState state;
        try {
            state = stateOf(answer.answer());
        } catch (InvalidValueException e) {
            return new SpellingOutcome.Refused(key, Objects.requireNonNullElse(e.getMessage(), "Wrong path"));
        }
        return marks.markHeld(key, state, batchId)
                .<SpellingOutcome>map(SpellingOutcome.Marked::new)
                .orElseGet(() -> new SpellingOutcome.NotHeld(key));
    }

    private AliasState stateOf(PlaceAnswer.OfAgent answer) {
        return switch (answer) {
            case PlaceAnswer.Located located -> new AliasState.Resolved(paths.placesOf(located.paths(), Actor.AGENT));
            case PlaceAnswer.Remote _ -> new AliasState.Remote();
            case PlaceAnswer.Unsure _ -> new AliasState.Unsure();
            case PlaceAnswer.Ambiguous _ -> new AliasState.Ambiguous();
        };
    }

    /** Why the countries of the answer are not the place of the spelling; checked before a missing place is made. */
    private Optional<String> wrongCountry(String raw, PlaceAnswer.OfAgent answer) {
        if (!(answer instanceof PlaceAnswer.Located located)) {
            return Optional.empty();
        }
        List<String> ends = located.paths().stream()
                .flatMap(path -> countryAt(path.getLast()).stream())
                .toList();
        Set<String> countries = new TreeSet<>(ends);
        if (countries.isEmpty()) {
            return Optional.empty();
        }
        String codes = String.join(", ", countries);
        return switch (CountrySpelling.fit(
                raw, countries, ends.size() == located.paths().size())) {
            case NAMED -> Optional.empty();
            case NAMES_MORE -> Optional.of(NAMES_MORE.formatted(raw, codes, codes));
            case OTHER_COUNTRY -> Optional.of(OTHER_COUNTRY.formatted(raw, codes));
            case COUNTRY_LEFT_OUT -> Optional.of(COUNTRY_LEFT_OUT.formatted(raw, codes));
        };
    }

    /** The code of the country the step names; empty for any other place and for one that {@link PlacePaths} refuses. */
    private Optional<String> countryAt(PlaceStep step) {
        String id = step.id();
        if (id != null) {
            return places.findById(id)
                    .filter(place -> place.kind() == PlaceKind.COUNTRY)
                    .map(Place::code);
        }
        return Optional.ofNullable(step.code())
                .map(code -> code.strip().toUpperCase(Locale.ROOT))
                .filter(code -> step.kind() == PlaceKind.COUNTRY && ISO_COUNTRIES.contains(code));
    }
}
