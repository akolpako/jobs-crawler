package io.github.akolpako.jobscrawler.adapter.in.mcp.evaluation;

import io.github.akolpako.jobscrawler.application.port.in.evaluation.Submitted;
import java.util.List;

/** @param unanswered keys of the places of the batch freed unanswered once no vacancy waited */
record SubmittedView(
        List<AcceptedView> accepted,
        List<String> skipped,
        int pending,
        List<PlaceOutcomeView> places,
        List<String> unanswered) {

    static SubmittedView from(Submitted submitted) {
        return new SubmittedView(
                submitted.accepted().stream().map(AcceptedView::from).toList(),
                submitted.skipped(),
                submitted.pending(),
                submitted.places().stream().map(PlaceOutcomeView::from).toList(),
                submitted.unanswered());
    }
}
