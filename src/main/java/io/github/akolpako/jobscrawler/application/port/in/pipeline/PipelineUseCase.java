package io.github.akolpako.jobscrawler.application.port.in.pipeline;

import io.github.akolpako.jobscrawler.application.port.in.evaluation.EvaluateUseCase;

/** The pipeline at a glance. */
public interface PipelineUseCase {

    /**
     * The stages now. Closes the evaluation records that are over on the way, see
     * {@link EvaluateUseCase#activity()}.
     */
    Pipeline pipeline();
}
