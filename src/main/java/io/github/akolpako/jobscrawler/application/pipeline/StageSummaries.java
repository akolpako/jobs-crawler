package io.github.akolpako.jobscrawler.application.pipeline;

import java.util.Objects;

/** The summaries of the stages the pipeline is built from, in the order of the stages. */
public record StageSummaries(
        CollectSummary collect, EvaluateSummary evaluate, ReviewSummary review, ApplySummary apply) {

    public StageSummaries {
        Objects.requireNonNull(collect, "collect");
        Objects.requireNonNull(evaluate, "evaluate");
        Objects.requireNonNull(review, "review");
        Objects.requireNonNull(apply, "apply");
    }
}
