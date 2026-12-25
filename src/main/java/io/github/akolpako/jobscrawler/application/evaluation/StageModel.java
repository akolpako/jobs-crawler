package io.github.akolpako.jobscrawler.application.evaluation;

import io.github.akolpako.jobscrawler.domain.model.CostProfile;
import io.github.akolpako.jobscrawler.domain.model.ModelRef;
import io.github.akolpako.jobscrawler.domain.model.StepTokens;
import java.util.function.Function;

/**
 * The model a stage calls and the step of the cost profile one vacancy of its batches is estimated by.
 *
 * @param perVacancy {@link CostProfile#filter} or {@link CostProfile#rating}
 */
record StageModel(ModelRef model, Function<CostProfile, StepTokens> perVacancy) {}
