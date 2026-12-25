package io.github.akolpako.jobscrawler.domain.run;

import io.github.akolpako.jobscrawler.domain.model.AiTask;
import io.github.akolpako.jobscrawler.domain.model.Effort;
import io.github.akolpako.jobscrawler.domain.model.ModelRef;
import io.github.akolpako.jobscrawler.domain.model.TaskProblem;
import java.util.Objects;
import org.jspecify.annotations.Nullable;

/** What one task of a run works with, settled once before its first call. */
public sealed interface RunTask {

    AiTask task();

    /**
     * The task has a model.
     *
     * @param effort    {@code null} when the server knows no levels of the model, and in records written before runs
     *     kept it
     * @param insteadOf the first model of the tier's list, when the tier gave another one; {@code null} when it gave
     *     the first, when the user chose by hand, and in records written before runs kept it
     * @param fallback  whether the tier gave another model than the first of its list; true without {@code insteadOf}
     *     in records written before runs kept the replaced model
     */
    record Chosen(
            AiTask task,
            ModelRef model,
            @Nullable Effort effort,
            @Nullable String insteadOf,
            boolean fallback) implements RunTask {

        public Chosen {
            Objects.requireNonNull(task, "task");
            Objects.requireNonNull(model, "model");
            if (insteadOf != null && !fallback) {
                throw new IllegalArgumentException("A replaced model without a fallback");
            }
        }

        /** A model whose fallback follows from the replaced one. */
        public Chosen(AiTask task, ModelRef model, @Nullable Effort effort, @Nullable String insteadOf) {
            this(task, model, effort, insteadOf, insteadOf != null);
        }
    }

    /** The user wants the task, and the run goes on without it. */
    record Blocked(AiTask task, TaskProblem problem) implements RunTask {

        public Blocked {
            Objects.requireNonNull(task, "task");
            Objects.requireNonNull(problem, "problem");
        }
    }
}
