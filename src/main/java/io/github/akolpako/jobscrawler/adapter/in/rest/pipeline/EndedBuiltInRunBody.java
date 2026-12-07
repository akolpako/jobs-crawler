package io.github.akolpako.jobscrawler.adapter.in.rest.pipeline;

import io.github.akolpako.jobscrawler.adapter.in.rest.shared.ApiKeys;
import io.github.akolpako.jobscrawler.adapter.in.rest.shared.KeysOf;
import io.github.akolpako.jobscrawler.application.port.in.evaluation.EndedBuiltInRun;
import io.github.akolpako.jobscrawler.domain.run.StopReason;
import java.math.BigDecimal;
import java.time.Instant;
import org.jspecify.annotations.Nullable;

/**
 * The latest run of the built-in evaluation that has ended.
 *
 * @param evaluated vacancies the filter and the rating of the run decided on
 * @param costUsd   what the run spent, in dollars; {@code null} when a price is unknown
 */
record EndedBuiltInRunBody(
        String runId,
        Instant finishedAt,
        int evaluated,
        @Nullable BigDecimal costUsd,
        @KeysOf(StopReason.class) String stopReason) {

    static EndedBuiltInRunBody from(EndedBuiltInRun run) {
        return new EndedBuiltInRunBody(
                run.runId(), run.finishedAt(), run.evaluated(), run.costUsd(), ApiKeys.of(run.stopReason()));
    }
}
