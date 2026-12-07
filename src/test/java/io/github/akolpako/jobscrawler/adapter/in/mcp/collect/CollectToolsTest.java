package io.github.akolpako.jobscrawler.adapter.in.mcp.collect;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;

import io.github.akolpako.jobscrawler.adapter.in.mcp.shared.McpCalls;
import io.github.akolpako.jobscrawler.adapter.in.mcp.shared.McpSliceTest;
import io.github.akolpako.jobscrawler.adapter.in.mcp.shared.ToolCallAssert;
import io.github.akolpako.jobscrawler.application.port.in.collect.CollectCommand;
import io.github.akolpako.jobscrawler.application.port.in.collect.CollectUseCase;
import io.github.akolpako.jobscrawler.application.port.in.collect.CollectionInProgressException;
import io.github.akolpako.jobscrawler.application.port.in.run.QueryRunsUseCase;
import io.github.akolpako.jobscrawler.application.port.out.shared.Paging;
import io.github.akolpako.jobscrawler.application.port.out.shared.ResultPage;
import io.github.akolpako.jobscrawler.domain.fixture.SourceRequestFixture;
import io.github.akolpako.jobscrawler.domain.run.Run;
import io.github.akolpako.jobscrawler.domain.run.RunCounters;
import io.github.akolpako.jobscrawler.domain.run.RunMark;
import io.github.akolpako.jobscrawler.domain.run.RunRefusal;
import io.github.akolpako.jobscrawler.domain.run.RunSnapshot;
import io.github.akolpako.jobscrawler.domain.run.RunStage;
import io.github.akolpako.jobscrawler.domain.run.RunState;
import io.github.akolpako.jobscrawler.domain.run.RunStatus;
import io.github.akolpako.jobscrawler.domain.run.RunTrigger;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.web.servlet.assertj.MockMvcTester;

@McpSliceTest
class CollectToolsTest {

    private static final Instant STARTED_AT = Instant.parse("2026-11-15T08:00:00Z");

    @Autowired
    private MockMvcTester mvc;

    @Autowired
    private CollectUseCase collect;

    @Autowired
    private QueryRunsUseCase runs;

    private McpCalls mcp;

    @BeforeEach
    void setUp() {
        mcp = new McpCalls(mvc);
    }

    @Test
    void collectRun_noArguments_collectsEverySource() {
        given(collect.start(new CollectCommand(null, false, RunTrigger.AGENT))).willReturn(List.of("r1", "r2"));

        ToolCallAssert.assertThat(mcp.call("collect_run")).isJson("{\"runIds\": [\"r1\", \"r2\"]}");
    }

    @Test
    void collectRun_sourceAndDryRun_areStarted() {
        given(collect.start(any())).willReturn(List.of("r3"));

        mcp.call("collect_run", Map.of("source", "jobsch", "dryRun", true));

        verify(collect).start(new CollectCommand("jobsch", true, RunTrigger.AGENT));
    }

    @Test
    void collectRun_collectionInProgress_answersErrorWithItsRuns() {
        given(collect.start(any())).willThrow(new CollectionInProgressException(List.of("r1")));

        ToolCallAssert.assertThat(mcp.call("collect_run")).isError("Eine Sammlung läuft bereits: Läufe r1");
    }

    @Test
    void runsLast_noLimit_returnsTenNewestRuns() {
        Run running = Run.restore(new RunSnapshot(
                "r1",
                RunStage.COLLECT,
                "jobsch",
                false,
                "launch-1",
                RunTrigger.AGENT,
                RunState.RUNNING,
                new RunCounters(40, 12, 3, 9, 7, 25, 0, 0, 0),
                Set.of(RunMark.LIMIT),
                List.of(),
                STARTED_AT,
                null,
                null,
                null,
                null,
                null,
                null,
                null,
                1L,
                List.of()));
        Paging paging = new Paging(0, CollectTools.DEFAULT_RUNS);
        given(runs.list(paging)).willReturn(new ResultPage<>(List.of(running), paging, 1));

        ToolCallAssert.assertThat(mcp.call("runs_last")).isJson("""
                [{"id": "r1", "stage": "collect", "source": "jobsch", "dryRun": false, "launchId": "launch-1",
                  "trigger": "agent", "status": "running",
                  "counters": {"found": 40, "new": 12, "titleRejected": 3, "saved": 9, "fetched": 7,
                               "requests": 25, "closed": 0, "taken": 0, "submitted": 0},
                  "marks": ["limit"], "errors": [], "startedAt": "2026-11-15T08:00:00Z", "requests": []}]""");
    }

    @Test
    void runsLast_blockedRun_showsRefusal() {
        Run blocked = Run.restore(new RunSnapshot(
                "r2",
                RunStage.COLLECT,
                "linkedin",
                false,
                "launch-1",
                RunTrigger.AGENT,
                new RunState.Finished(RunStatus.OK, STARTED_AT.plusSeconds(30)),
                RunCounters.ZERO,
                Set.of(RunMark.BLOCKED),
                List.of("LinkedIn search 'java' page 1: HTTP 429, blocked"),
                STARTED_AT,
                null,
                null,
                new RunRefusal(2, 14, List.of("Retry-After", "X-Li-Uuid")),
                null,
                null,
                null,
                null,
                3L,
                List.of()));
        Paging paging = new Paging(0, CollectTools.DEFAULT_RUNS);
        given(runs.list(paging)).willReturn(new ResultPage<>(List.of(blocked), paging, 1));

        ToolCallAssert.assertThat(mcp.call("runs_last")).containsJson("""
                [{"id": "r2", "marks": ["blocked"],
                  "refusal": {"request": 2, "secondsFromStart": 14, "headers": ["Retry-After", "X-Li-Uuid"]}}]""");
    }

    @Test
    void runsLast_linkedInRun_showsItsJournal() {
        Run linkedIn = Run.restore(new RunSnapshot(
                "r4",
                RunStage.COLLECT,
                "linkedin",
                false,
                "launch-1",
                RunTrigger.AGENT,
                new RunState.Finished(RunStatus.OK, STARTED_AT.plusSeconds(30)),
                RunCounters.ZERO,
                Set.of(),
                List.of(),
                STARTED_AT,
                null,
                null,
                null,
                null,
                null,
                null,
                null,
                1L,
                List.of(SourceRequestFixture.create().sentAt(STARTED_AT, 900).build())));
        Paging paging = new Paging(0, CollectTools.DEFAULT_RUNS);
        given(runs.list(paging)).willReturn(new ResultPage<>(List.of(linkedIn), paging, 1));

        ToolCallAssert.assertThat(mcp.call("runs_last")).containsJson("""
                [{"id": "r4",
                  "requests": [{"n": 1, "endpoint": "search", "target": "start=0", "attempt": 1, "sentAt": "2026-11-15T08:00:00Z",
                              "ms": 900, "status": 429, "outcome": "throttled", "fabric": "prod-lor1",
                              "pop": "pop-ezh1", "setCookieNames": ["ccookie"]}]}]""");
    }

    @Test
    void runsLast_stepOfBuiltInRun_namesTheRun() {
        Run step = Run.restore(new RunSnapshot(
                "r6",
                RunStage.RATING,
                null,
                false,
                null,
                null,
                RunState.RUNNING,
                RunCounters.evaluation(3, 0),
                Set.of(),
                List.of(),
                STARTED_AT,
                null,
                null,
                null,
                null,
                "r7",
                null,
                null,
                1L,
                List.of()));
        Paging paging = new Paging(0, CollectTools.DEFAULT_RUNS);
        given(runs.list(paging)).willReturn(new ResultPage<>(List.of(step), paging, 1));

        ToolCallAssert.assertThat(mcp.call("runs_last")).containsJson("""
                [{"id": "r6", "stage": "rating", "builtInRunId": "r7"}]""");
    }

    @Test
    void runsLast_limitOutOfRange_answersError() {
        ToolCallAssert.assertThat(mcp.call("runs_last", Map.of("limit", 51)))
                .isError("limit muss zwischen 1 und 50 liegen");
        verifyNoInteractions(runs);
    }
}
