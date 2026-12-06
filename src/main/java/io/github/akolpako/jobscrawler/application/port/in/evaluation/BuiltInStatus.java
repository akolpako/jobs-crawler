package io.github.akolpako.jobscrawler.application.port.in.evaluation;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.Objects;
import org.jspecify.annotations.Nullable;

/**
 * The built-in evaluation now, for the button on Evaluate.
 *
 * @param runId     the run that goes; {@code null} when none does
 * @param startedAt the start of that run; {@code null} when none goes
 * @param taken     vacancies the run took so far; 0 when none goes
 * @param costUsd   what the run spent so far; {@code null} when none goes or a price is unknown
 * @param costLimitUsd the limit by money the run started with; {@code null} when none goes or it has no such limit
 * @param skipped   vacancies the recent runs gave up on, left for the agent
 * @param blockedBy why a run cannot start now; {@code null} when it can or one goes
 */
public record BuiltInStatus(
        State state,
        @Nullable String runId,
        @Nullable Instant startedAt,
        int taken,
        @Nullable BigDecimal costUsd,
        @Nullable BigDecimal costLimitUsd,
        int skipped,
        @Nullable Blocker blockedBy) {

    public BuiltInStatus {
        Objects.requireNonNull(state, "state");
    }

    public boolean canStart() {
        return state == State.IDLE && blockedBy == null;
    }

    public enum State {
        IDLE,
        RUNNING,
        /** The user asked the run to stop; it ends after the call in progress. */
        STOPPING
    }

    public enum Blocker {
        KEY_MISSING,
        NOTHING_WAITS,
        PRICE_UNKNOWN
    }
}
