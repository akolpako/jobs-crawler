package io.github.akolpako.jobscrawler.application.model;

import io.github.akolpako.jobscrawler.application.port.out.evaluation.ModelTarget;
import io.github.akolpako.jobscrawler.application.port.out.model.ModelTables;
import io.github.akolpako.jobscrawler.domain.model.CostProfile;
import io.github.akolpako.jobscrawler.domain.model.ModelLimits;
import io.github.akolpako.jobscrawler.domain.model.ModelRef;
import io.github.akolpako.jobscrawler.domain.model.ModelTable;
import io.github.akolpako.jobscrawler.domain.model.StepTokens;
import io.github.akolpako.jobscrawler.domain.model.TokenUsage;
import io.github.akolpako.jobscrawler.domain.run.Run;
import io.github.akolpako.jobscrawler.domain.run.StopReason;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.Optional;
import java.util.function.Consumer;
import java.util.function.Function;
import org.jspecify.annotations.Nullable;

/**
 * What one run that calls a model spent, and whether it may make another call: the record is read again before each,
 * so that a stop from another instance or the limit by money ends it.
 *
 * @param limits {@code null} for a run without limits, as a call for CV advice is
 * @param tables the prices of each provider; a call to one without a table has no price
 */
public record RunMeter(
        String runId, MeteredRuns runs, @Nullable ModelLimits limits, ModelTables tables) {

    /** Why the run must not make another call; empty when it may. */
    public Optional<StopReason> beforeCall() {
        Run run = runs.read(runId);
        if (run.stopRequested()) {
            return Optional.of(StopReason.STOPPED);
        }
        BigDecimal spent = run.modelCostUsd();
        ModelLimits bound = limits;
        if (bound == null || spent == null) {
            return Optional.empty();
        }
        BigDecimal limit = bound.costUsd();
        if (limit.signum() > 0 && spent.compareTo(limit) >= 0) {
            return Optional.of(StopReason.LIMIT_COST);
        }
        return Optional.empty();
    }

    /** What the run has spent so far; empty when the price of a model it used is unknown. */
    public Optional<BigDecimal> spent() {
        return Optional.ofNullable(runs.read(runId).modelCostUsd());
    }

    /** {@link #affordable(ModelRef, Function, BigDecimal, int)} at the estimate of the table alone. */
    public int affordable(ModelRef model, Function<CostProfile, StepTokens> step, int most) {
        return affordable(model, step, BigDecimal.ZERO, most);
    }

    /**
     * How many units of a step what is left of the limit by money pays for, so that the run does not start what would
     * take it past the limit.
     *
     * @param step    the step of {@link CostProfile} one unit is estimated by, at the prices of the table
     * @param atLeast what one unit is estimated to cost when that is more than the estimate of the table, as what the
     *                units taken so far really cost
     * @return at most {@code most}; {@code most} itself when there is no limit by money, no table, no price of the
     *     model or the estimate is free
     */
    public int affordable(ModelRef model, Function<CostProfile, StepTokens> step, BigDecimal atLeast, int most) {
        ModelLimits bound = limits;
        ModelTable known = tables.table(model.provider()).orElse(null);
        if (bound == null || bound.costUsd().signum() == 0 || known == null) {
            return most;
        }
        Optional<BigDecimal> unit = known.unitCost(model.model(), step.apply(known.profile()));
        Optional<BigDecimal> spent = spent();
        if (unit.isEmpty() || spent.isEmpty()) {
            return most;
        }
        BigDecimal estimate = unit.get().max(atLeast);
        if (estimate.signum() <= 0) {
            return most;
        }
        BigDecimal left = bound.costUsd().subtract(spent.get());
        if (left.signum() <= 0) {
            return 0;
        }
        BigDecimal units = left.divide(estimate, 0, RoundingMode.FLOOR);
        return units.compareTo(BigDecimal.valueOf(most)) >= 0 ? most : units.intValueExact();
    }

    /** Whether the user asked the run to stop, read again; a client asks it while it waits to call again. */
    public boolean stopRequested() {
        return runs.read(runId).stopRequested();
    }

    /**
     * Adds what a call used to the usage of its model, with its cost when the model has a price.
     *
     * @return the cost of the call; {@code null} when the model has no price
     */
    public @Nullable BigDecimal used(ModelTarget target, TokenUsage usage) {
        BigDecimal cost = tables.table(target.provider())
                .flatMap(table -> table.costOfCall(target.model(), usage))
                .orElse(null);
        runs.change(runId, run -> run.used(target.ref(), usage, cost));
        return cost;
    }

    /** Changes the record of the run, read again. */
    public Run change(Consumer<Run> change) {
        return runs.change(runId, change);
    }
}
