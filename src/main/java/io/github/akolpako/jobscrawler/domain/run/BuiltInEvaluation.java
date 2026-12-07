package io.github.akolpako.jobscrawler.domain.run;

import io.github.akolpako.jobscrawler.domain.model.ModelChoice;
import io.github.akolpako.jobscrawler.domain.model.ModelLimits;
import io.github.akolpako.jobscrawler.domain.model.ProviderKind;
import io.github.akolpako.jobscrawler.domain.model.TokenUsage;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import org.jspecify.annotations.Nullable;

/**
 * What only a run of the built-in evaluation has: how its models were to be chosen and which were, its limits, what
 * it used and how far it got.
 *
 * @param choice the choice of the AI settings at the start
 * @param chosen {@code null} until the run chose its models; read through {@link #findModels()}
 * @param usage    by model, in the order of first use
 * @param counters what the steps stored
 * @param refused  the vacancies the run gave up on, in the order it did
 */
public record BuiltInEvaluation(
        ProviderKind provider,
        ModelChoice choice,
        ModelLimits limits,
        @Nullable ChosenModels chosen,
        List<ModelUsage> usage,
        BuiltInCounters counters,
        List<RefusedVacancy> refused,
        Progress progress) {

    public BuiltInEvaluation {
        Objects.requireNonNull(provider, "provider");
        Objects.requireNonNull(choice, "choice");
        Objects.requireNonNull(limits, "limits");
        Objects.requireNonNull(progress, "progress");
        usage = List.copyOf(usage);
        Objects.requireNonNull(counters, "counters");
        refused = List.copyOf(refused);
    }

    static BuiltInEvaluation started(ProviderKind provider, ModelChoice choice, ModelLimits limits) {
        return new BuiltInEvaluation(
                provider,
                choice,
                limits,
                null,
                List.of(),
                BuiltInCounters.ZERO,
                List.of(),
                new Progress.Running(false));
    }

    /** The models of the run; empty until it chose them, and for a run that found none. */
    public Optional<ChosenModels> findModels() {
        return Optional.ofNullable(chosen);
    }

    /** The cost of every call together; {@code null} when the price of a model used is unknown. */
    public @Nullable BigDecimal costUsd() {
        BigDecimal total = BigDecimal.ZERO.setScale(2);
        for (ModelUsage used : usage) {
            BigDecimal cost = used.costUsd();
            if (cost == null) {
                return null;
            }
            total = total.add(cost);
        }
        return total;
    }

    /** Why the run ended; empty while it goes. */
    public Optional<StopReason> findStopReason() {
        return progress instanceof Progress.Ended ended ? Optional.of(ended.reason()) : Optional.empty();
    }

    public boolean stopRequested() {
        return progress instanceof Progress.Running running && running.stopRequested();
    }

    /** @throws IllegalStateException when the models are chosen already: they do not change within a run */
    BuiltInEvaluation withModels(ChosenModels models) {
        if (chosen != null) {
            throw new IllegalStateException("The models of a run are chosen once");
        }
        return new BuiltInEvaluation(
                provider, choice, limits, Objects.requireNonNull(models), usage, counters, refused, progress);
    }

    BuiltInEvaluation used(String model, TokenUsage tokens, @Nullable BigDecimal cost) {
        List<ModelUsage> changed = new ArrayList<>(usage);
        int index = indexOf(model);
        if (index < 0) {
            changed.add(new ModelUsage(model, tokens, cost));
        } else {
            changed.set(index, changed.get(index).plus(tokens, cost));
        }
        return new BuiltInEvaluation(provider, choice, limits, chosen, changed, counters, refused, progress);
    }

    BuiltInEvaluation counted(BuiltInCounters more) {
        return new BuiltInEvaluation(provider, choice, limits, chosen, usage, counters.plus(more), refused, progress);
    }

    BuiltInEvaluation refused(RefusedVacancy vacancy) {
        List<RefusedVacancy> changed = new ArrayList<>(refused);
        changed.add(Objects.requireNonNull(vacancy, "vacancy"));
        return new BuiltInEvaluation(provider, choice, limits, chosen, usage, counters, changed, progress);
    }

    BuiltInEvaluation stopping() {
        return new BuiltInEvaluation(
                provider, choice, limits, chosen, usage, counters, refused, new Progress.Running(true));
    }

    BuiltInEvaluation ended(StopReason reason) {
        return new BuiltInEvaluation(
                provider, choice, limits, chosen, usage, counters, refused, new Progress.Ended(reason));
    }

    private int indexOf(String model) {
        for (int i = 0; i < usage.size(); i++) {
            if (usage.get(i).model().equals(model)) {
                return i;
            }
        }
        return -1;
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
