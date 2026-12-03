package io.github.akolpako.jobscrawler.domain.run;

import java.time.Instant;
import java.util.Objects;

/** Whether a {@link Run} is still running or how and when it ended: only an ended run has an end. */
public sealed interface RunState {

    RunState RUNNING = new Running();

    RunStatus status();

    record Running() implements RunState {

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
