package io.github.akolpako.jobscrawler.application.port.in.cv;

import io.github.akolpako.jobscrawler.domain.run.StopReason;
import java.util.Objects;

/** Where the latest call for recommendations on one target stands. */
public sealed interface AdviceProgress {

    /** No call goes and the latest did not fail: what is stored, if anything, is the result. */
    record Idle() implements AdviceProgress {}

    /** A call goes on some instance. */
    record Running(String runId) implements AdviceProgress {

        public Running {
            Objects.requireNonNull(runId, "runId");
        }
    }

    /**
     * The latest call failed after what is stored; a call left {@code running} with its lock free reads as
     * {@link StopReason#INTERRUPTED}.
     */
    record Failed(String runId, StopReason reason) implements AdviceProgress {

        public Failed {
            Objects.requireNonNull(runId, "runId");
            Objects.requireNonNull(reason, "reason");
        }
    }
}
