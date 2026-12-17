package io.github.akolpako.jobscrawler.adapter.in.mcp.collect;

import io.github.akolpako.jobscrawler.adapter.in.mcp.shared.McpKeys;
import io.github.akolpako.jobscrawler.domain.run.Run;
import java.time.Instant;
import java.util.List;
import java.util.Objects;
import org.jspecify.annotations.Nullable;

/**
 * @param launchId the start of the collector a collect run belongs to; {@code null} for an evaluation run and an
 *                 old collect run
 * @param trigger  {@code null} for an evaluation run
 * @param refusal    the answer that blocked or throttled the run; {@code null} unless a site did, and for a run
 *                   blocked before refusals were recorded
 * @param model    the model the evaluating agent named; {@code null} for a collect run and when it named none
 * @param builtInRunId the run of the built-in evaluation whose batch opened this filter or rating record; {@code
 *     null} when the agent's batch did, and for every other stage
 * @param cardCheck what the card check of a collect run did; {@code null} for every other run and a collect run that
 *     checked no cards
 */
public record RunView(
        String id,
        String stage,
        @Nullable String source,
        boolean dryRun,
        @Nullable String launchId,
        @Nullable String trigger,
        String status,
        CountersView counters,
        List<String> marks,
        List<String> errors,
        Instant startedAt,
        @Nullable Instant finishedAt,
        @Nullable RefusalView refusal,
        @Nullable String model,
        @Nullable String builtInRunId,
        @Nullable CardCheckView cardCheck) {

    public static RunView from(Run run) {
        return new RunView(
                Objects.requireNonNull(run.id(), "stored run has no id"),
                McpKeys.of(run.stage()),
                run.source(),
                run.dryRun(),
                run.launchId(),
                McpKeys.ofNullable(run.trigger()),
                McpKeys.of(run.status()),
                CountersView.from(run.counters()),
                run.marks().stream().map(McpKeys::of).toList(),
                run.errors(),
                run.startedAt(),
                run.finishedAt().orElse(null),
                RefusalView.from(run),
                run.model(),
                run.builtInRunId(),
                run.cardCheck().map(CardCheckView::from).orElse(null));
    }
}
