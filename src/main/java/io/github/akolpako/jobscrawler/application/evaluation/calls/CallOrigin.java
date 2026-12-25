package io.github.akolpako.jobscrawler.application.evaluation.calls;

import io.github.akolpako.jobscrawler.application.port.in.evaluation.EvaluationStage;
import io.github.akolpako.jobscrawler.application.port.out.evaluation.ModelTarget;
import io.github.akolpako.jobscrawler.domain.model.Effort;
import io.github.akolpako.jobscrawler.domain.model.ProviderKind;
import org.jspecify.annotations.Nullable;

/** Where the calls on one batch come from: the run, the batch and the model, never the key. */
record CallOrigin(
        String runId,
        EvaluationStage stage,
        String batchId,
        ProviderKind provider,
        String model,
        @Nullable Effort effort) {

    /** The same batch, asked of another model. */
    CallOrigin askedOf(ModelTarget target) {
        return new CallOrigin(runId, stage, batchId, target.provider(), target.model(), target.effort());
    }
}
