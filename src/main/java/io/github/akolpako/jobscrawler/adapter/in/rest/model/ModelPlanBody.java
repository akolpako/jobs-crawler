package io.github.akolpako.jobscrawler.adapter.in.rest.model;

import io.github.akolpako.jobscrawler.adapter.in.rest.shared.ApiKeys;
import io.github.akolpako.jobscrawler.adapter.in.rest.shared.KeysOf;
import io.github.akolpako.jobscrawler.domain.model.AiSettings;
import io.github.akolpako.jobscrawler.domain.model.AiTask;
import io.github.akolpako.jobscrawler.domain.model.StageWorker;
import java.util.Arrays;
import java.util.List;
import org.jspecify.annotations.Nullable;

/**
 * The plan of the AI tasks.
 *
 * @param tasks    every task, in the order of the stages
 * @param evaluate who filters and rates
 * @param prepare  who prepares an application
 * @param version  to send back with a save; {@code null} when nothing is stored
 */
record ModelPlanBody(
        List<TaskChoiceBody> tasks,
        @KeysOf(StageWorker.class) String evaluate,
        @KeysOf(StageWorker.class) String prepare,
        ModelLimitsBody limits,
        @Nullable Long version) {

    static ModelPlanBody from(AiSettings plan) {
        return new ModelPlanBody(
                Arrays.stream(AiTask.values())
                        .map(task -> TaskChoiceBody.from(task, plan.choice(task)))
                        .toList(),
                ApiKeys.of(plan.evaluate()),
                ApiKeys.of(plan.prepare()),
                ModelLimitsBody.from(plan.limits()),
                plan.version());
    }
}
