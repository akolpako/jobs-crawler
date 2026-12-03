package io.github.akolpako.jobscrawler.adapter.in.mcp.evaluation;

import io.github.akolpako.jobscrawler.application.port.in.evaluation.Submitted;
import java.util.List;

record SubmittedView(List<AcceptedView> accepted, List<String> skipped, int pending, List<PlaceOutcomeView> places) {

    static SubmittedView from(Submitted submitted) {
        return new SubmittedView(
                submitted.accepted().stream().map(AcceptedView::from).toList(),
                submitted.skipped(),
                submitted.pending(),
                submitted.places().stream().map(PlaceOutcomeView::from).toList());
    }
}
