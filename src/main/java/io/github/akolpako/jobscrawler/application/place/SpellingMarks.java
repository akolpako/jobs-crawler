package io.github.akolpako.jobscrawler.application.place;

import io.github.akolpako.jobscrawler.application.port.in.place.UnknownSpellingException;
import io.github.akolpako.jobscrawler.application.port.out.place.PlaceRepository;
import io.github.akolpako.jobscrawler.application.port.out.vacancy.VacancyRepository;
import io.github.akolpako.jobscrawler.application.shared.OptimisticRetry;
import io.github.akolpako.jobscrawler.domain.place.AliasState;
import io.github.akolpako.jobscrawler.domain.place.PlaceAlias;
import io.github.akolpako.jobscrawler.domain.shared.Actor;
import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.Optional;

/**
 * Writes the state of a spelling, then gives its vacancies its places. A spelling is read again on a conflict; its
 * vacancies take its places in one partial update, which a whole write of an older copy cannot undo.
 */
final class SpellingMarks {

    private final PlaceRepository places;
    private final VacancyRepository vacancies;
    private final Clock clock;

    SpellingMarks(PlaceRepository places, VacancyRepository vacancies, Clock clock) {
        this.places = places;
        this.vacancies = vacancies;
        this.clock = clock;
    }

    PlaceAlias mark(String key, AliasState state, Actor by) {
        PlaceAlias stored = OptimisticRetry.call(() -> {
            PlaceAlias alias = places.findAlias(key).orElseThrow(() -> new UnknownSpellingException(key));
            return places.updateAlias(alias.marked(state, by, clock.instant()));
        });
        vacancies.locate(key, state.placeIds());
        return stored;
    }

    /**
     * Marks a spelling only while batch {@code batchId} holds it, so that a mark of the user made meanwhile stays.
     *
     * @return empty when the batch no longer holds it
     */
    Optional<PlaceAlias> markHeld(String key, AliasState state, String batchId) {
        Optional<PlaceAlias> stored = OptimisticRetry.call(() -> places.findAlias(key)
                .filter(alias -> alias.leasedTo(batchId, clock.instant()))
                .map(alias -> places.updateAlias(alias.marked(state, Actor.AGENT, clock.instant()))));
        stored.ifPresent(alias -> vacancies.locate(key, state.placeIds()));
        return stored;
    }

    /**
     * Marks a spelling with the place the server's directory has for it, only while it waits free and nobody decided
     * on it: a mark of the agent or the user, a batch that holds it, and a spelling the user made wait again stay.
     *
     * @return whether it was marked
     */
    boolean markWaiting(String key, String placeId) {
        AliasState state = new AliasState.Resolved(List.of(placeId));
        Optional<PlaceAlias> stored = OptimisticRetry.call(() -> places.findAlias(key)
                .filter(alias -> undecided(alias, clock.instant()))
                .map(alias -> places.updateAlias(alias.marked(state, Actor.SYSTEM, clock.instant()))));
        stored.ifPresent(alias -> vacancies.locate(key, state.placeIds()));
        return stored.isPresent();
    }

    /** Whether the spelling waits as it was first stored: no batch holds it and the user did not take its mark off. */
    static boolean undecided(PlaceAlias alias, Instant now) {
        return alias.by() == Actor.SYSTEM && alias.free(now);
    }

    /** Every spelling of place {@code from} names {@code to} instead, and so do its vacancies. */
    void replacePlace(String from, String to) {
        for (PlaceAlias found : places.findAliasesOfPlace(from)) {
            PlaceAlias stored = OptimisticRetry.call(() -> {
                PlaceAlias alias = places.findAlias(found.key()).orElse(found);
                return places.updateAlias(alias.replacePlace(from, to));
            });
            vacancies.locate(stored.key(), stored.state().placeIds());
        }
    }
}
