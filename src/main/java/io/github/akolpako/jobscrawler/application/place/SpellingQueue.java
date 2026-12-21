package io.github.akolpako.jobscrawler.application.place;

import io.github.akolpako.jobscrawler.application.port.in.place.CountSpellingsUseCase;
import io.github.akolpako.jobscrawler.application.port.in.place.PlaceAnswer;
import io.github.akolpako.jobscrawler.application.port.in.place.SpellingAnswer;
import io.github.akolpako.jobscrawler.application.port.in.place.SpellingBatch;
import io.github.akolpako.jobscrawler.application.port.in.place.SpellingOutcome;
import io.github.akolpako.jobscrawler.application.port.in.place.SpellingTask;
import io.github.akolpako.jobscrawler.application.port.out.place.PlaceRepository;
import io.github.akolpako.jobscrawler.application.port.out.shared.ConcurrentUpdateException;
import io.github.akolpako.jobscrawler.application.port.out.vacancy.VacancyRepository;
import io.github.akolpako.jobscrawler.domain.place.AliasState;
import io.github.akolpako.jobscrawler.domain.place.AliasState.AliasKind;
import io.github.akolpako.jobscrawler.domain.place.PlaceAlias;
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
import java.util.Map;
import java.util.Objects;
import java.util.Set;

/**
 * The spellings waiting for the filter agent, handed out in its batches. A spelling is leased like a vacancy, with
 * its version, so that two batches on any instances never get one spelling; one the batch does not answer is free
 * again when the lease runs out. Only spellings of vacancies compared for duplicates are handed out, the most named
 * first.
 */
public final class SpellingQueue implements CountSpellingsUseCase {

    private final PlaceRepository places;
    private final VacancyRepository vacancies;
    private final Clock clock;
    private final SpellingMarks marks;
    private final PlacePaths paths;
    private final KnownPlaces known;

    public SpellingQueue(PlaceStores stores, TownFileService towns, Clock clock) {
        this.places = stores.places();
        this.vacancies = stores.vacancies();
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
            try {
                taken.add(new SpellingTask(
                        places.updateAlias(alias.lease(lease, now)), counts.getOrDefault(alias.key(), 0L), example));
            } catch (ConcurrentUpdateException e) {
                // Another batch took it, or it was marked meanwhile: not this batch's.
            }
        }
        return new SpellingBatch(taken, known.of(taken));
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

    /** Marks the spellings the batch holds as answered; an answer that cannot be taken is refused with its reason. */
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
        boolean held = places.findAlias(key)
                .map(alias -> alias.leasedTo(batchId, clock.instant()))
                .orElse(false);
        if (!held) {
            return notHeld(key);
        }
        AliasState state;
        try {
            state = stateOf(answer.answer());
        } catch (InvalidValueException e) {
            return new SpellingOutcome.Refused(key, Objects.requireNonNullElse(e.getMessage(), "Wrong path"));
        }
        return marks.markHeld(key, state, batchId)
                .<SpellingOutcome>map(SpellingOutcome.Marked::new)
                .orElseGet(() -> notHeld(key));
    }

    private AliasState stateOf(PlaceAnswer answer) {
        return switch (answer) {
            case PlaceAnswer.Located located -> new AliasState.Resolved(paths.placesOf(located.paths(), Actor.AGENT));
            case PlaceAnswer.Remote _ -> new AliasState.Remote();
            case PlaceAnswer.Unsure _ -> new AliasState.Unsure();
            case PlaceAnswer.Ambiguous _ -> new AliasState.Ambiguous();
        };
    }

    private static SpellingOutcome notHeld(String key) {
        return new SpellingOutcome.Refused(key, "Not a spelling of this batch, or its lease ran out");
    }
}
