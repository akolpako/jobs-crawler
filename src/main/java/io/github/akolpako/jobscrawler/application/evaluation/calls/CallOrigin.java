package io.github.akolpako.jobscrawler.application.evaluation.calls;

import io.github.akolpako.jobscrawler.application.port.in.evaluation.EvaluationStage;
import io.github.akolpako.jobscrawler.domain.model.ProviderKind;

/** Where the calls on one batch come from: the run, the batch and the model, never the key. */
record CallOrigin(String runId, EvaluationStage stage, String batchId, ProviderKind provider, String model) {}
