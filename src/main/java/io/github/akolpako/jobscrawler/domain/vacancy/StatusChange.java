package io.github.akolpako.jobscrawler.domain.vacancy;

import io.github.akolpako.jobscrawler.domain.shared.Actor;
import java.time.Instant;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import org.jspecify.annotations.Nullable;

/**
 * One entry of a vacancy's history.
 *
 * @param from         {@code null} for the entry that creates the vacancy
 * @param rules        the keys of the hard rules that filtered the vacancy out, on a move to
 *                     {@link VacancyStatus#FILTERED}; empty on every other move and on entries written before the rules
 *                     were kept. The history is a journal of what happened, not a state, so an empty list stands for
 *                     "not recorded" rather than a wrong combination
 * @param closedReason why the vacancy was closed, on a move to {@link VacancyStatus#CLOSED}; {@code null} on every
 *                     other move and on entries written before the reason was kept
 */
public record StatusChange(
        Instant at,
        @Nullable VacancyStatus from,
        VacancyStatus to,
        Actor by,
        List<String> rules,
        @Nullable ClosedReason closedReason) {

    public StatusChange {
        Objects.requireNonNull(at, "at");
        Objects.requireNonNull(to, "to");
        Objects.requireNonNull(by, "by");
        rules = List.copyOf(rules);
    }

    /** When a history last moved to {@code status}; empty when it never did. */
    public static Optional<Instant> lastMoveTo(List<StatusChange> history, VacancyStatus status) {
        return history.reversed().stream()
                .filter(change -> change.to() == status)
                .map(StatusChange::at)
                .findFirst();
    }
}
