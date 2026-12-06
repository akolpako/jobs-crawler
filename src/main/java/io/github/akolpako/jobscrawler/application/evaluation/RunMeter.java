package io.github.akolpako.jobscrawler.application.evaluation;

import io.github.akolpako.jobscrawler.application.port.out.evaluation.ModelTarget;
import io.github.akolpako.jobscrawler.domain.model.ModelLimits;
import io.github.akolpako.jobscrawler.domain.model.ModelTable;
import io.github.akolpako.jobscrawler.domain.model.TokenUsage;
import io.github.akolpako.jobscrawler.domain.run.BuiltInEvaluation;
import io.github.akolpako.jobscrawler.domain.run.Run;
import io.github.akolpako.jobscrawler.domain.run.StopReason;
import java.math.BigDecimal;
import java.util.Optional;
import java.util.function.Consumer;
import org.jspecify.annotations.Nullable;

/**
 * What one run of the built-in evaluation spent, and whether it may make another call: the record is read again
 * before each, so that a stop from another instance or the limit by money ends it.
 *
 * @param table {@code null} when the server has no table of the provider: no call has a price then
 */
record RunMeter(
        String runId,
        BuiltInJournal journal,
        ModelLimits limits,
        @Nullable ModelTable table) {

    /** Why the run must not make another call; empty when it may. */
    Optional<StopReason> beforeCall() {
        BuiltInEvaluation evaluation = journal.read(runId).builtIn().orElseThrow();
        if (evaluation.stopRequested()) {
            return Optional.of(StopReason.STOPPED);
        }
        BigDecimal spent = evaluation.costUsd();
        BigDecimal limit = limits.costUsd();
        if (spent != null && limit.signum() > 0 && spent.compareTo(limit) >= 0) {
            return Optional.of(StopReason.LIMIT_COST);
        }
        return Optional.empty();
    }

    /** Whether the user asked the run to stop, read again; a client asks it while it waits to call again. */
    boolean stopRequested() {
        return journal.read(runId).builtIn().orElseThrow().stopRequested();
    }

    /** Adds what a call used to the usage of its model, with its cost when the model has a price. */
    void used(ModelTarget target, TokenUsage usage) {
        ModelTable known = table;
        BigDecimal cost = known == null
                ? null
                : known.find(target.model())
                        .map(model -> known.costOf(model, usage))
                        .orElse(null);
        journal.change(runId, run -> run.used(target.model(), usage, cost));
    }

    /** Changes the record of the run, read again. */
    Run change(Consumer<Run> change) {
        return journal.change(runId, change);
    }
}
