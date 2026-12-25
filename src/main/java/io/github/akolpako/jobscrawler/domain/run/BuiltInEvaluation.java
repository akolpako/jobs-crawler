package io.github.akolpako.jobscrawler.domain.run;

import io.github.akolpako.jobscrawler.domain.model.AiTask;
import io.github.akolpako.jobscrawler.domain.model.ModelChoice;
import io.github.akolpako.jobscrawler.domain.model.ModelLimits;
import io.github.akolpako.jobscrawler.domain.model.ModelRef;
import io.github.akolpako.jobscrawler.domain.model.ProviderKind;
import io.github.akolpako.jobscrawler.domain.model.TokenUsage;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import org.jspecify.annotations.Nullable;

/**
 * What only a run of the built-in evaluation has: how its models were to be chosen and which each task got, its
 * limits, what it used and how far it got.
 *
 * @param choice the choice of the AI settings at the start
 * @param tasks    what each task works with, in the order it was settled; empty until the run chose its models, and
 *     for a run that found none
 * @param usage    by model, in the order of first use
 * @param counters what the steps stored
 * @param refused  the vacancies the run gave up on, in the order it did
 */
public record BuiltInEvaluation(
        ProviderKind provider,
        ModelChoice choice,
        ModelLimits limits,
        List<RunTask> tasks,
        List<ModelUsage> usage,
        BuiltInCounters counters,
        List<RefusedVacancy> refused,
        Progress progress) {

    public BuiltInEvaluation {
        Objects.requireNonNull(provider, "provider");
        Objects.requireNonNull(choice, "choice");
        Objects.requireNonNull(limits, "limits");
        Objects.requireNonNull(progress, "progress");
        tasks = List.copyOf(tasks);
        usage = List.copyOf(usage);
        Objects.requireNonNull(counters, "counters");
        refused = List.copyOf(refused);
    }

    static BuiltInEvaluation started(ProviderKind provider, ModelChoice choice, ModelLimits limits) {
        return new BuiltInEvaluation(
                provider,
                choice,
                limits,
                List.of(),
                List.of(),
                BuiltInCounters.ZERO,
                List.of(),
                new Progress.Running(false));
    }

    /** The model of the task; empty when the run has none for it, or did not settle the task. */
    public Optional<RunTask.Chosen> findModel(AiTask task) {
        return tasks.stream()
                .filter(settled -> settled.task() == task)
                .filter(RunTask.Chosen.class::isInstance)
                .map(RunTask.Chosen.class::cast)
                .findFirst();
    }

    /** The cost of every call together; {@code null} when the price of a model used is unknown. */
    public @Nullable BigDecimal costUsd() {
        return ModelUsage.totalCostUsd(usage);
    }

    /** Why the run ended; empty while it goes. */
    public Optional<StopReason> findStopReason() {
        return progress instanceof Progress.Ended ended ? Optional.of(ended.reason()) : Optional.empty();
    }

    public boolean stopRequested() {
        return progress instanceof Progress.Running running && running.stopRequested();
    }

    /** @throws IllegalStateException when one of the tasks is settled already: its model does not change within a run */
    BuiltInEvaluation withTasks(List<RunTask> more) {
        List<RunTask> changed = new ArrayList<>(tasks);
        for (RunTask task : more) {
            if (changed.stream().anyMatch(settled -> settled.task() == task.task())) {
                throw new IllegalStateException("The model of a task is chosen once: " + task.task());
            }
            changed.add(task);
        }
        return new BuiltInEvaluation(provider, choice, limits, changed, usage, counters, refused, progress);
    }

    BuiltInEvaluation used(ModelRef model, TokenUsage tokens, @Nullable BigDecimal cost) {
        List<ModelUsage> changed = ModelUsage.add(usage, model, tokens, cost);
        return new BuiltInEvaluation(provider, choice, limits, tasks, changed, counters, refused, progress);
    }

    BuiltInEvaluation counted(BuiltInCounters more) {
        return new BuiltInEvaluation(provider, choice, limits, tasks, usage, counters.plus(more), refused, progress);
    }

    BuiltInEvaluation refused(RefusedVacancy vacancy) {
        List<RefusedVacancy> changed = new ArrayList<>(refused);
        changed.add(Objects.requireNonNull(vacancy, "vacancy"));
        return new BuiltInEvaluation(provider, choice, limits, tasks, usage, counters, changed, progress);
    }

    BuiltInEvaluation stopping() {
        return new BuiltInEvaluation(
                provider, choice, limits, tasks, usage, counters, refused, new Progress.Running(true));
    }

    BuiltInEvaluation ended(StopReason reason) {
        return new BuiltInEvaluation(
                provider, choice, limits, tasks, usage, counters, refused, new Progress.Ended(reason));
    }

    /** Whether the run still goes, and whether the user asked it to stop, or why it ended. */
    public sealed interface Progress {

        record Running(boolean stopRequested) implements Progress {}

        record Ended(StopReason reason) implements Progress {

            public Ended {
                Objects.requireNonNull(reason, "reason");
            }
        }
    }
}
