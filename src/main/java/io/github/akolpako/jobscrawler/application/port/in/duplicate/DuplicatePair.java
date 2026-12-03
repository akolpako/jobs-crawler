package io.github.akolpako.jobscrawler.application.port.in.duplicate;

import io.github.akolpako.jobscrawler.domain.duplicate.DuplicateDecision;
import io.github.akolpako.jobscrawler.domain.vacancy.Vacancy;
import java.util.Objects;
import org.jspecify.annotations.Nullable;

/**
 * A pair of the journal of duplicates as it stands: its latest entry and both vacancies.
 *
 * @param decision the latest entry on the pair
 * @param checked  the latest entry of the server on the pair, with the signals it read; the same as {@code decision}
 *                 when the server decided last, {@code null} when only the user decided on the pair
 * @param vacancy  vacancy {@link DuplicateDecision#vacancyId()}; {@code null} when it is no longer stored
 * @param other    vacancy {@link DuplicateDecision#otherId()}; {@code null} when it is no longer stored
 */
public record DuplicatePair(
        DuplicateDecision decision,
        @Nullable DuplicateDecision checked,
        @Nullable Vacancy vacancy,
        @Nullable Vacancy other) {

    public DuplicatePair {
        Objects.requireNonNull(decision, "decision");
    }
}
