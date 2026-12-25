package io.github.akolpako.jobscrawler.adapter.in.rest.pipeline;

import io.github.akolpako.jobscrawler.adapter.in.rest.shared.ApiKeys;
import io.github.akolpako.jobscrawler.adapter.in.rest.shared.KeysOf;
import io.github.akolpako.jobscrawler.application.port.in.evaluation.BuiltInStatus;
import io.github.akolpako.jobscrawler.application.port.in.evaluation.EndedBuiltInRun;
import io.github.akolpako.jobscrawler.domain.model.AiTask;
import java.math.BigDecimal;
import java.time.Instant;
import org.jspecify.annotations.Nullable;

/**
 * The built-in evaluation, for the play button of Evaluate.
 *
 * @param state     {@code stopping} once the user asked the run to stop, until it ends
 * @param runId     the run that goes; {@code null} when none does
 * @param startedAt its start; {@code null} when none goes
 * @param taken     vacancies the run took so far
 * @param costUsd   what the run spent so far, in dollars; {@code null} when none goes or a price is unknown
 * @param costLimitUsd the limit by money the run started with, in dollars; {@code null} when none goes or it has
 *     no such limit
 * @param skipped   vacancies the built-in evaluation gave up on, left for the agent
 * @param canStart  nothing goes and nothing blocks a start
 * @param blockedBy why a run cannot start; {@code null} when it can or one goes
 * @param unpricedModel the model chosen by hand the server has no price of, when that blocks a start; {@code null}
 *     otherwise
 * @param taskWithoutModel the task without which no run starts and for which nothing is chosen, when that blocks a
 *     start; {@code null} otherwise
 * @param lastEnded the latest run that has ended; {@code null} while one goes or before the first
 */
record BuiltInStageBody(
        @KeysOf(BuiltInStatus.State.class) String state,
        @Nullable String runId,
        @Nullable Instant startedAt,
        int taken,
        @Nullable BigDecimal costUsd,
        @Nullable BigDecimal costLimitUsd,
        int skipped,
        boolean canStart,
        @KeysOf(BuiltInStatus.Blocker.class) @Nullable String blockedBy,
        @Nullable String unpricedModel,
        @KeysOf(AiTask.class) @Nullable String taskWithoutModel,
        @Nullable EndedBuiltInRunBody lastEnded) {

    static BuiltInStageBody from(BuiltInStatus status) {
        EndedBuiltInRun lastEnded = status.lastEnded();
        return new BuiltInStageBody(
                ApiKeys.of(status.state()),
                status.runId(),
                status.startedAt(),
                status.taken(),
                status.costUsd(),
                status.costLimitUsd(),
                status.skipped(),
                status.canStart(),
                ApiKeys.ofNullable(status.blockedBy()),
                status.unpricedModel(),
                ApiKeys.ofNullable(status.taskWithoutModel()),
                lastEnded == null ? null : EndedBuiltInRunBody.from(lastEnded));
    }
}
