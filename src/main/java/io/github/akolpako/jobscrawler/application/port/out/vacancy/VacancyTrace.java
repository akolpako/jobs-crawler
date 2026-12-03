package io.github.akolpako.jobscrawler.application.port.out.vacancy;

import io.github.akolpako.jobscrawler.domain.evaluation.Criteria;
import io.github.akolpako.jobscrawler.domain.evaluation.FilterResult;
import io.github.akolpako.jobscrawler.domain.evaluation.Rating;
import io.github.akolpako.jobscrawler.domain.vacancy.DuplicateLink;
import io.github.akolpako.jobscrawler.domain.vacancy.Lease;
import io.github.akolpako.jobscrawler.domain.vacancy.StatusChange;
import io.github.akolpako.jobscrawler.domain.vacancy.Vacancy;
import io.github.akolpako.jobscrawler.domain.vacancy.VacancyState;
import io.github.akolpako.jobscrawler.domain.vacancy.VacancyStatus;
import java.time.Instant;
import java.util.List;
import java.util.Objects;
import org.jspecify.annotations.Nullable;

/**
 * A vacancy without its text, for the pipeline summary and the statistics.
 *
 * @param companyId      {@code null} when the posting hides the employer
 * @param company        {@code null} when the posting hides the employer
 * @param titleMatch     the fail word that rejected the title; {@code null} otherwise
 * @param rules          the hard rules or {@code company_blocked} that filtered the vacancy out; empty unless it
 *                       is {@code filtered}
 * @param group          the band of the rating; {@code null} until the vacancy is rated
 * @param rejectReason   the key of the reason; {@code null} unless the user rejected it
 * @param rejectLabel    the label of the reason; {@code null} unless the user rejected it, and when rejected before labels
 * @param lease          the last evaluation lease; {@code null} when there was none or it was released
 * @param otherMark      the agent's text of the {@code other} mark; {@code null} when the vacancy has none
 * @param evaluatedAt    the last change of the evaluation; {@code null} when there is none
 * @param watched        the vacancy is on the watch list
 * @param duplicateOf    the earlier vacancy it may repeat; {@code null} when it is linked to none
 */
public record VacancyTrace(
        String id,
        @Nullable String companyId,
        @Nullable String company,
        String role,
        VacancyStatus status,
        List<StatusChange> history,
        @Nullable String titleMatch,
        List<String> rules,
        @Nullable String group,
        @Nullable String rejectReason,
        @Nullable String rejectLabel,
        @Nullable Lease lease,
        @Nullable String otherMark,
        @Nullable Instant evaluatedAt,
        boolean watched,
        @Nullable DuplicateLink duplicateOf) {

    public VacancyTrace {
        Objects.requireNonNull(id, "id");
        Objects.requireNonNull(role, "role");
        Objects.requireNonNull(status, "status");
        history = List.copyOf(history);
        rules = List.copyOf(rules);
    }

    /** The trace of a stored vacancy. */
    public static VacancyTrace of(Vacancy vacancy) {
        FilterResult filter = vacancy.evaluation().findFilter().orElse(null);
        Rating rating = vacancy.evaluation().findRating().orElse(null);
        List<String> rules =
                vacancy.status() == VacancyStatus.FILTERED && filter != null ? filter.ruleKeys() : List.of();
        return new VacancyTrace(
                Objects.requireNonNull(vacancy.id(), "stored vacancy has no id"),
                vacancy.companyId(),
                vacancy.company(),
                vacancy.role(),
                vacancy.status(),
                vacancy.history(),
                vacancy.titleMatch().orElse(null),
                rules,
                rating == null ? null : rating.group(),
                vacancy.rejection().map(VacancyState.Rejected::reason).orElse(null),
                vacancy.rejection().map(VacancyState.Rejected::label).orElse(null),
                vacancy.lease(),
                vacancy.evaluation().marks().stream()
                        .filter(mark -> Criteria.OTHER.equals(mark.key()))
                        .map(Criteria.Mark::text)
                        .filter(Objects::nonNull)
                        .findFirst()
                        .orElse(null),
                vacancy.evaluation().findEvaluatedAt().orElse(null),
                vacancy.watched(),
                vacancy.duplicateOf());
    }
}
