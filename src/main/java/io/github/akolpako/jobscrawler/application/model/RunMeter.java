package io.github.akolpako.jobscrawler.application.model;

import io.github.akolpako.jobscrawler.application.port.out.evaluation.ModelTarget;
import io.github.akolpako.jobscrawler.domain.model.ModelLimits;
import io.github.akolpako.jobscrawler.domain.model.ModelTable;
import io.github.akolpako.jobscrawler.domain.model.TokenUsage;
import io.github.akolpako.jobscrawler.domain.run.Run;
import io.github.akolpako.jobscrawler.domain.run.StopReason;
import java.math.BigDecimal;
import java.util.Optional;
import java.util.function.Consumer;
import org.jspecify.annotations.Nullable;

/**
 * What one run that calls a model spent, and whether it may make another call: the record is read again before each,
 * so that a stop from another instance or the limit by money ends it.
 *
 * @param limits {@code null} for a run without limits, as a call for CV advice is
 * @param table  {@code null} when the server has no table of the provider: no call has a price then
 */
public record RunMeter(
        String runId,
        MeteredRuns runs,
        @Nullable ModelLimits limits,
        @Nullable ModelTable table) {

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
        ModelTable known = table;
        BigDecimal cost = known == null
                ? null
                : known.find(target.model())
                        .map(model -> known.costOf(model, usage))
                        .orElse(null);
        runs.change(runId, run -> run.used(target.model(), usage, cost));
        return cost;
    }

    /** Changes the record of the run, read again. */
    public Run change(Consumer<Run> change) {
        return runs.change(runId, change);
    }
}
