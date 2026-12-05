package io.github.akolpako.jobscrawler.application.port.out.evaluation;

import io.github.akolpako.jobscrawler.application.port.in.evaluation.Batch;
import io.github.akolpako.jobscrawler.application.port.in.evaluation.EvaluationStage;
import io.github.akolpako.jobscrawler.domain.shared.MainLanguage;
import java.util.List;
import java.util.Objects;

/**
 * One call for the verdicts of the hard rules and the answers on places of a filter batch.
 *
 * @param guide       how to judge, the same text the agent reads
 * @param batch       its vacancies, places and the criteria they are leased with
 * @param corrections the earlier answers of this call and why each was not taken, oldest first
 */
public record FilterCall(
        ModelTarget target, String guide, MainLanguage language, Batch batch, List<ModelCorrection> corrections) {

    public FilterCall {
        Objects.requireNonNull(target, "target");
        Objects.requireNonNull(guide, "guide");
        Objects.requireNonNull(language, "language");
        Objects.requireNonNull(batch, "batch");
        if (batch.stage() != EvaluationStage.FILTER) {
            throw new IllegalArgumentException("A filter call takes a filter batch, not " + batch.stage());
        }
        corrections = List.copyOf(corrections);
    }
}
