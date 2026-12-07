package io.github.akolpako.jobscrawler.application.port.in.evaluation;

import io.github.akolpako.jobscrawler.domain.run.StopReason;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.Objects;
import org.jspecify.annotations.Nullable;

/**
 * The latest run of the built-in evaluation that has ended, for the line under Evaluate on Digest.
 *
 * @param evaluated vacancies the filter and the rating of the run decided on
 * @param costUsd   what the run spent; {@code null} when a price is unknown
 */
public record EndedBuiltInRun(
        String runId,
        Instant finishedAt,
        int evaluated,
        @Nullable BigDecimal costUsd,
        StopReason stopReason) {

    public EndedBuiltInRun {
        Objects.requireNonNull(runId, "runId");
        Objects.requireNonNull(finishedAt, "finishedAt");
        Objects.requireNonNull(stopReason, "stopReason");
    }
}
