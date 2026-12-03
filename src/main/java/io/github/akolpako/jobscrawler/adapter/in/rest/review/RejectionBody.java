package io.github.akolpako.jobscrawler.adapter.in.rest.review;

import io.github.akolpako.jobscrawler.domain.evaluation.RejectReason;
import io.github.akolpako.jobscrawler.domain.vacancy.StatusChange;
import io.github.akolpako.jobscrawler.domain.vacancy.Vacancy;
import io.github.akolpako.jobscrawler.domain.vacancy.VacancyState;
import io.github.akolpako.jobscrawler.domain.vacancy.VacancyStatus;
import java.time.Instant;
import org.jspecify.annotations.Nullable;

/**
 * Why and when the user turned a vacancy of the list of rejected ones down.
 *
 * @param reason   the key of the reject reason
 * @param label    the reason in words, as it read when the vacancy was rejected; the key in words for a rejection
 *                 that stored no label
 * @param prepared the application was prepared before the rejection, so the vacancy cannot go back to Review
 */
record RejectionBody(String reason, String label, Instant at, boolean prepared) {

    /** @return {@code null} unless the vacancy is rejected */
    static @Nullable RejectionBody of(Vacancy vacancy) {
        VacancyState.Rejected rejected = vacancy.rejection().orElse(null);
        if (rejected == null) {
            return null;
        }
        String label = rejected.label();
        return new RejectionBody(
                rejected.reason(),
                label == null ? RejectReason.labelOf(rejected.reason()) : label,
                StatusChange.lastMoveTo(vacancy.history(), VacancyStatus.REJECTED)
                        .orElseThrow(),
                vacancy.preparation().isPresent());
    }
}
