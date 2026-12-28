package io.github.akolpako.jobscrawler.domain.run;

import io.github.akolpako.jobscrawler.domain.model.AiTask;
import io.github.akolpako.jobscrawler.domain.model.ModelLimits;
import io.github.akolpako.jobscrawler.domain.model.ModelRef;
import io.github.akolpako.jobscrawler.domain.model.ModelTier;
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
 * @param tier     the tier every task was on at the start; {@code null} when the user chose for some of them
 * @param tasks    what each task works with, in the order it was settled; empty until the run chose its models, and
 *     for a run that found none
 * @param usage    by model, in the order of first use
 * @param counters what the steps stored
 * @param refused  the vacancies the run gave up on, in the order it did
 */
public record BuiltInEvaluation(
        ProviderKind provider,
        @Nullable ModelTier tier,
        ModelLimits limits,
        List<RunTask> tasks,
        List<ModelUsage> usage,
        BuiltInCounters counters,
        List<RefusedVacancy> refused,
        Progress progress) {

    public BuiltInEvaluation {
        Objects.requireNonNull(provider, "provider");
        Objects.requireNonNull(limits, "limits");
        Objects.requireNonNull(progress, "progress");
        tasks = List.copyOf(tasks);
        usage = List.copyOf(usage);
        Objects.requireNonNull(counters, "counters");
        refused = List.copyOf(refused);
    }

    static BuiltInEvaluation started(ProviderKind provider, @Nullable ModelTier tier, ModelLimits limits) {
        return new BuiltInEvaluation(
                provider,
                tier,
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

    /** Empty while the run goes, when no task stopped it, and in records written before runs kept it. */
    public Optional<FailedTask> findFailedTask() {
        return progress instanceof Progress.Ended ended ? Optional.ofNullable(ended.failed()) : Optional.empty();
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
        return new BuiltInEvaluation(provider, tier, limits, changed, usage, counters, refused, progress);
    }

    /** With {@code task} in place of what was settled for the same task. */
    BuiltInEvaluation blocked(RunTask.Blocked task) {
        List<RunTask> changed = tasks.stream()
                .map(settled -> settled.task() == task.task() ? task : settled)
                .toList();
        return new BuiltInEvaluation(provider, tier, limits, changed, usage, counters, refused, progress);
    }

    BuiltInEvaluation used(ModelRef model, TokenUsage tokens, @Nullable BigDecimal cost) {
        List<ModelUsage> changed = ModelUsage.add(usage, model, tokens, cost);
        return new BuiltInEvaluation(provider, tier, limits, tasks, changed, counters, refused, progress);
    }

    BuiltInEvaluation counted(BuiltInCounters more) {
        return new BuiltInEvaluation(provider, tier, limits, tasks, usage, counters.plus(more), refused, progress);
    }

    BuiltInEvaluation refused(RefusedVacancy vacancy) {
        List<RefusedVacancy> changed = new ArrayList<>(refused);
        changed.add(Objects.requireNonNull(vacancy, "vacancy"));
        return new BuiltInEvaluation(provider, tier, limits, tasks, usage, counters, changed, progress);
    }

    BuiltInEvaluation stopping() {
        return new BuiltInEvaluation(
                provider, tier, limits, tasks, usage, counters, refused, new Progress.Running(true));
    }

    BuiltInEvaluation ended(StopReason reason, @Nullable FailedTask failed) {
        return new BuiltInEvaluation(
                provider, tier, limits, tasks, usage, counters, refused, new Progress.Ended(reason, failed));
    }

    /** Whether the run still goes, and whether the user asked it to stop, or why it ended. */
    public sealed interface Progress {

        record Running(boolean stopRequested) implements Progress {}

        /** @param failed {@code null} unless the failure of a task stopped the run, and it was recorded */
        record Ended(StopReason reason, @Nullable FailedTask failed) implements Progress {

            public Ended {
                Objects.requireNonNull(reason, "reason");
            }

            public Ended(StopReason reason) {
                this(reason, null);
            }
        }
    }
}
