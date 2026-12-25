package io.github.akolpako.jobscrawler.application.model;

import io.github.akolpako.jobscrawler.domain.model.AiTask;
import io.github.akolpako.jobscrawler.domain.model.Effort;
import io.github.akolpako.jobscrawler.domain.model.ModelRef;
import io.github.akolpako.jobscrawler.domain.model.TaskProblem;
import io.github.akolpako.jobscrawler.domain.run.RunTask;
import java.util.Objects;
import java.util.Optional;
import org.jspecify.annotations.Nullable;

/** What the settings give one task: a model, or why there is none. */
public sealed interface TaskModel {

    AiTask task();

    /** The task as a run records it; empty for one the user does not want. */
    Optional<RunTask> recorded();

    /**
     * @param effort    {@code null} when the server knows no levels of the model
     * @param insteadOf the first model of the tier's list, when the key may not use it; {@code null} when the model is
     *     the first or was chosen by hand
     */
    record Ready(
            AiTask task,
            ModelRef model,
            @Nullable Effort effort,
            @Nullable String insteadOf) implements TaskModel {

        public Ready {
            Objects.requireNonNull(task, "task");
            Objects.requireNonNull(model, "model");
        }

        @Override
        public Optional<RunTask> recorded() {
            return Optional.of(new RunTask.Chosen(task, model, effort, insteadOf));
        }
    }

    /** The user does not want the task. */
    record Off(AiTask task) implements TaskModel {

        public Off {
            Objects.requireNonNull(task, "task");
        }

        @Override
        public Optional<RunTask> recorded() {
            return Optional.empty();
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
        public Optional<RunTask> recorded() {
            return Optional.of(new RunTask.Blocked(task, problem));
        }
    }
}
