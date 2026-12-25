package io.github.akolpako.jobscrawler.application.model;

import io.github.akolpako.jobscrawler.domain.model.AiTask;
import io.github.akolpako.jobscrawler.domain.model.ModelRef;
import io.github.akolpako.jobscrawler.domain.model.TaskProblem;
import io.github.akolpako.jobscrawler.domain.run.RunTask;
import java.util.Objects;
import org.jspecify.annotations.Nullable;

/** What the settings give one task: a model, or why there is none. */
public sealed interface TaskModel {

    AiTask task();

    /** The task as a run records it. */
    RunTask recorded();

    /**
     * @param insteadOf the first model of the tier's list, when the key may not use it; {@code null} when the model is
     *     the first or was chosen by hand
     */
    record Ready(AiTask task, ModelRef model, @Nullable String insteadOf) implements TaskModel {

        public Ready {
            Objects.requireNonNull(task, "task");
            Objects.requireNonNull(model, "model");
        }

        @Override
        public RunTask recorded() {
            return new RunTask.Chosen(task, model, insteadOf);
        }
    }

    /** @param detail a sentence for the journal of a run, without the period */
    record Blocked(AiTask task, TaskProblem problem, String detail) implements TaskModel {

        public Blocked {
            Objects.requireNonNull(task, "task");
            Objects.requireNonNull(problem, "problem");
            Objects.requireNonNull(detail, "detail");
        }

        @Override
        public RunTask recorded() {
            return new RunTask.Blocked(task, problem);
        }
    }
}
