package io.github.akolpako.jobscrawler.domain.run;

import java.time.Instant;
import java.util.Objects;
import org.jspecify.annotations.Nullable;

/** Whether a {@link Run} is still running or how and when it ended: only an ended run has an end. */
public sealed interface RunState {

    /** Running without a known next attempt. */
    RunState RUNNING = new Running(null);

    RunStatus status();

    /**
     * @param next the attempt a collection run waits for or is sending; {@code null} while the last answer is being
     *             stored and for a run that sends no requests
     */
    record Running(@Nullable NextAttempt next) implements RunState {

        @Override
        public RunStatus status() {
            return RunStatus.RUNNING;
        }
    }

    /** @param status {@link RunStatus#OK} or {@link RunStatus#FAILED} */
    record Finished(RunStatus status, Instant at) implements RunState {

        public Finished {
            Objects.requireNonNull(status, "status");
            Objects.requireNonNull(at, "at");
            if (status == RunStatus.RUNNING) {
                throw new IllegalArgumentException("A finished run is ok or failed, not running");
            }
        }
    }
}
