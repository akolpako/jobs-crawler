package io.github.akolpako.jobscrawler.adapter.in.rest.run;

import io.github.akolpako.jobscrawler.adapter.in.rest.shared.ApiKeys;
import io.github.akolpako.jobscrawler.adapter.in.rest.shared.KeysOf;
import io.github.akolpako.jobscrawler.domain.model.AiTask;
import io.github.akolpako.jobscrawler.domain.model.ProviderKind;
import io.github.akolpako.jobscrawler.domain.run.FailedTask;
import org.jspecify.annotations.Nullable;

/**
 * The task whose failure stopped a run of the built-in evaluation.
 *
 * @param provider {@code null} when no model is chosen for the task
 * @param model    the name of the model; {@code null} when the task failed before it had one
 */
public record FailedTaskBody(
        @KeysOf(AiTask.class) String task,
        @KeysOf(ProviderKind.class) @Nullable String provider,
        @Nullable String model) {

    public static FailedTaskBody from(FailedTask failed) {
        return new FailedTaskBody(ApiKeys.of(failed.task()), ApiKeys.ofNullable(failed.provider()), failed.model());
    }
}
