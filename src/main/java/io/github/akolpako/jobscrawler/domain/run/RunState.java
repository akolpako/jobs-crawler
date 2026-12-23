package io.github.akolpako.jobscrawler.domain.run;

import java.time.Instant;
import java.util.Objects;
import org.jspecify.annotations.Nullable;

/** Whether a {@link Run} is still running or how and when it ended: only an ended run has an end. */
public sealed interface RunState {

    /** Running without a known next attempt. */
    RunState RUNNING = new Running(null, false);

    RunStatus status();

    /**
     * @param next the attempt a collection run waits for or is sending; {@code null} while the last answer is being
     *             stored and for a run that sends no requests
     * @param stopRequested whether the user asked a collect run to stop; a run of the built-in evaluation keeps its
     *                      own request in {@link BuiltInEvaluation}
     */
    record Running(@Nullable NextAttempt next, boolean stopRequested) implements RunState {

        @Override
        public RunStatus status() {
            return RunStatus.RUNNING;
        }
    }

    /** A run that is over, however it ended. */
    sealed interface Ended extends RunState {

        Instant at();
    }

    /** @param status {@link RunStatus#OK} or {@link RunStatus#FAILED} */
    record Finished(RunStatus status, Instant at) implements Ended {

        public Finished {
            Objects.requireNonNull(status, "status");
            Objects.requireNonNull(at, "at");
            if (status == RunStatus.RUNNING) {
                throw new IllegalArgumentException("A finished run is ok or failed, not running");
            }
        }
    }

    /**
     * A collect run skipped, without a request, because its source was paused. The values are those of the time of
     * the skip: a later change of the settings does not change why this run was skipped.
     *
     * @param next               what held the source and from when a run was allowed
     * @param minIntervalMinutes {@code limits.minIntervalMinutes} of the source at that time
     */
    record Paused(Instant at, NextRun next, int minIntervalMinutes) implements Ended {

        public Paused {
            Objects.requireNonNull(at, "at");
            Objects.requireNonNull(next, "next");
            if (minIntervalMinutes < 0) {
                throw new IllegalArgumentException("minIntervalMinutes is negative: " + minIntervalMinutes);
            }
        }

        @Override
        public RunStatus status() {
            return RunStatus.FAILED;
        }
    }
}
