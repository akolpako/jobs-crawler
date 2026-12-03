package io.github.akolpako.jobscrawler.adapter.in.mcp.duplicate;

import io.github.akolpako.jobscrawler.application.port.in.duplicate.DuplicatePair;
import io.github.akolpako.jobscrawler.domain.vacancy.Vacancy;
import org.jspecify.annotations.Nullable;

/**
 * A pair of the journal by its latest decision.
 *
 * @param checked the latest decision of the server with its signals, when the user decided last; {@code null}
 *                otherwise
 * @param vacancy the vacancy decided on; {@code null} when it is no longer stored
 * @param other   the other vacancy; {@code null} when it is no longer stored
 */
record DuplicatePairView(
        DecisionView decision,
        @Nullable DecisionView checked,
        @Nullable PostingView vacancy,
        @Nullable PostingView other) {

    static DuplicatePairView from(DuplicatePair pair) {
        var checked = pair.checked();
        return new DuplicatePairView(
                DecisionView.from(pair.decision()),
                checked == null || checked.equals(pair.decision()) ? null : DecisionView.from(checked),
                postingOf(pair.vacancy()),
                postingOf(pair.other()));
    }

    private static @Nullable PostingView postingOf(@Nullable Vacancy vacancy) {
        return vacancy == null ? null : PostingView.from(vacancy);
    }
}
