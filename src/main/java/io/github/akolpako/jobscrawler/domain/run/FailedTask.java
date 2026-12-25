package io.github.akolpako.jobscrawler.domain.run;

import io.github.akolpako.jobscrawler.domain.model.AiTask;
import io.github.akolpako.jobscrawler.domain.model.ProviderKind;
import java.util.Objects;
import org.jspecify.annotations.Nullable;

/**
 * The task whose failure stopped a run of the built-in evaluation.
 *
 * @param provider {@code null} when the user has chosen no model for the task
 * @param model    the name of the model, or its id when the server knows no name; {@code null} when the task failed
 *     before it had one
 */
public record FailedTask(
        AiTask task,
        @Nullable ProviderKind provider,
        @Nullable String model) {

    public FailedTask {
        Objects.requireNonNull(task, "task");
    }
}
