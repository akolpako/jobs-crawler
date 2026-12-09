package io.github.akolpako.jobscrawler.adapter.in.mcp.collect;

import io.github.akolpako.jobscrawler.adapter.in.mcp.shared.McpRefusal;
import io.github.akolpako.jobscrawler.adapter.in.mcp.shared.ToolResults;
import io.github.akolpako.jobscrawler.application.port.in.collect.CollectCommand;
import io.github.akolpako.jobscrawler.application.port.in.collect.CollectUseCase;
import io.github.akolpako.jobscrawler.application.port.in.run.QueryRunsUseCase;
import io.github.akolpako.jobscrawler.application.port.out.shared.Paging;
import io.github.akolpako.jobscrawler.domain.run.RunTrigger;
import io.github.akolpako.jobscrawler.domain.shared.InvalidValueException;
import io.modelcontextprotocol.spec.McpSchema.CallToolResult;
import org.jspecify.annotations.Nullable;
import org.springframework.ai.mcp.annotation.McpTool;
import org.springframework.ai.mcp.annotation.McpTool.McpAnnotations;
import org.springframework.ai.mcp.annotation.McpToolParam;
import org.springframework.stereotype.Component;

/** Starting a collection and reading the run journal. */
@Component
public class CollectTools {

    static final int DEFAULT_RUNS = 10;
    static final int MAX_RUNS = 50;

    private final CollectUseCase collect;
    private final QueryRunsUseCase runs;
    private final ToolResults results;

    CollectTools(CollectUseCase collect, QueryRunsUseCase runs, ToolResults results) {
        this.collect = collect;
        this.runs = runs;
        this.results = results;
    }

    @McpTool(
            name = "collect_run",
            description = """
            Starts collecting vacancies from the job sites in the background and returns the ids of the new runs, \
            one per source. Only one collection runs at a time: an error lists the runs of the one in progress. \
            A source collected less than its minimum interval ago, or out of its daily request budget, gets a \
            skipped run and sends no requests. Follow the runs with runs_last until none is running.""",
            annotations =
                    @McpAnnotations(
                            readOnlyHint = false,
                            destructiveHint = false,
                            idempotentHint = false,
                            openWorldHint = true))
    CallToolResult collectRun(
            @McpToolParam(
                            description = "Source id, for example jobsch; omit to collect every enabled source",
                            required = false)
                    @Nullable
                    String source,
            @McpToolParam(
                            description = "true to search and filter by title only, without saving vacancies or "
                                    + "downloading texts",
                            required = false)
                    @Nullable
                    Boolean dryRun) {
        return results.call(
                "collect_run",
                () -> new Started(collect.start(
                        new CollectCommand(blankToNull(source), Boolean.TRUE.equals(dryRun), RunTrigger.AGENT))));
    }

    @McpTool(
            name = "runs_last",
            description = """
            The latest runs of the journal, newest first: collect runs (one per source, with counters found, new, \
            titleRejected, saved, fetched, requests and marks such as limit, blocked, throttled, budget, skipped) and \
            evaluation runs of the stages filter and rating (counters taken and submitted). errors of a filter run \
            hold the English text of every refused evaluation_submit_filter call.""",
            annotations =
                    @McpAnnotations(
                            readOnlyHint = true,
                            destructiveHint = false,
                            idempotentHint = true,
                            openWorldHint = false))
    CallToolResult runsLast(
            @McpToolParam(
                            description = "How many runs, 1 to " + MAX_RUNS + "; default " + DEFAULT_RUNS,
                            required = false)
                    @Nullable
                    Integer limit) {
        return results.call("runs_last", () -> {
            int size = limit == null ? DEFAULT_RUNS : limit;
            if (size < 1 || size > MAX_RUNS) {
                throw new InvalidValueException(McpRefusal.LIMIT.with(MAX_RUNS));
            }
            return runs.list(new Paging(0, size)).items().stream()
                    .map(RunView::from)
                    .toList();
        });
    }

    private static @Nullable String blankToNull(@Nullable String value) {
        return value == null || value.isBlank() ? null : value.strip();
    }
}
