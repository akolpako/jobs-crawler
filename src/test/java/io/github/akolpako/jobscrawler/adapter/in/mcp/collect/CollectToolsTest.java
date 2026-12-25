package io.github.akolpako.jobscrawler.adapter.in.mcp.collect;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;

import io.github.akolpako.jobscrawler.adapter.in.mcp.shared.McpCalls;
import io.github.akolpako.jobscrawler.adapter.in.mcp.shared.McpSliceTest;
import io.github.akolpako.jobscrawler.adapter.in.mcp.shared.ToolCallAssert;
import io.github.akolpako.jobscrawler.application.fake.FakeRunRepository;
import io.github.akolpako.jobscrawler.application.port.in.collect.CollectCommand;
import io.github.akolpako.jobscrawler.application.port.in.collect.CollectUseCase;
import io.github.akolpako.jobscrawler.application.port.in.collect.CollectionInProgressException;
import io.github.akolpako.jobscrawler.application.port.in.run.QueryRunsUseCase;
import io.github.akolpako.jobscrawler.application.port.out.shared.Paging;
import io.github.akolpako.jobscrawler.application.port.out.shared.ResultPage;
import io.github.akolpako.jobscrawler.domain.fixture.ModelTableFixture;
import io.github.akolpako.jobscrawler.domain.fixture.RunFixture;
import io.github.akolpako.jobscrawler.domain.fixture.SourceRequestFixture;
import io.github.akolpako.jobscrawler.domain.run.CardCheckOutcome;
import io.github.akolpako.jobscrawler.domain.run.RequestOutcome;
import io.github.akolpako.jobscrawler.domain.run.Run;
import io.github.akolpako.jobscrawler.domain.run.RunCounters;
import io.github.akolpako.jobscrawler.domain.run.RunMark;
import io.github.akolpako.jobscrawler.domain.run.RunRefusal;
import io.github.akolpako.jobscrawler.domain.run.RunStage;
import io.github.akolpako.jobscrawler.domain.run.RunTrigger;
import java.time.Instant;
import java.util.List;
import java.util.Map;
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
        Run running = stored(RunFixture.collect()
                .withTrigger(RunTrigger.AGENT)
                .startedAt(STARTED_AT)
                .withCounters(new RunCounters(40, 12, 3, 9, 7, 25, 0, 4, 0, 0, null))
                .withMarks(RunMark.LIMIT));
        Paging paging = new Paging(0, CollectTools.DEFAULT_RUNS);
        given(runs.list(paging)).willReturn(new ResultPage<>(List.of(running), paging, 1));

        ToolCallAssert.assertThat(mcp.call("runs_last")).isJson("""
                [{"id": "r1", "stage": "collect", "source": "jobsch", "dryRun": false, "launchId": "launch-1",
                  "trigger": "agent", "status": "running",
                  "counters": {"found": 40, "new": 12, "titleRejected": 3, "saved": 9, "fetched": 7,
                               "requests": 25, "closed": 0, "merged": 4, "taken": 0, "submitted": 0},
                  "marks": ["limit"], "errors": [], "startedAt": "2026-11-15T08:00:00Z"}]""");
    }

    @Test
    void runsLast_filterRunWithRefusedSubmission_showsItsText() {
        Run filter = stored(RunFixture.evaluation(RunStage.FILTER)
                .startedAt(STARTED_AT)
                .withErrors("Vacancies not in the batch or already submitted: [c1]; nothing was stored."));
        Paging paging = new Paging(0, CollectTools.DEFAULT_RUNS);
        given(runs.list(paging)).willReturn(new ResultPage<>(List.of(filter), paging, 1));

        ToolCallAssert.assertThat(mcp.call("runs_last")).containsJson("""
                [{"stage": "filter",
                  "errors": ["Vacancies not in the batch or already submitted: [c1]; nothing was stored."]}]""");
    }

    @Test
    void runsLast_blockedRun_showsRefusal() {
        Run blocked = stored(RunFixture.collect()
                .withSource("linkedin")
                .startedAt(STARTED_AT)
                .withErrors("LinkedIn search 'java' page 1: HTTP 429, blocked")
                .withJournal(SourceRequestFixture.create()
                        .answered(429, RequestOutcome.BLOCKED)
                        .build())
                .blockedBy(new RunRefusal(2, 14, List.of("Retry-After", "X-Li-Uuid"), 2))
                .succeededAt(STARTED_AT.plusSeconds(30)));
        Paging paging = new Paging(0, CollectTools.DEFAULT_RUNS);
        given(runs.list(paging)).willReturn(new ResultPage<>(List.of(blocked), paging, 1));

        ToolCallAssert.assertThat(mcp.call("runs_last")).containsJson("""
                [{"id": "r1", "marks": ["blocked"],
                  "refusal": {"request": 2, "secondsFromStart": 14, "headers": ["Retry-After", "X-Li-Uuid"],
                              "searchPage": 2, "status": 429}}]""").hasNothingAt("/0/requests");
    }

    @Test
    void runsLast_collectRunWithCardCheck_showsItsCountsAndOutcome() {
        Run checked = stored(RunFixture.collect()
                .startedAt(STARTED_AT)
                .withCardModel(ModelTableFixture.HAIKU)
                .withCardCounters(40, 25, 5, 2)
                .withCardOutcome(CardCheckOutcome.LIMIT_TIME)
                .succeededAt(STARTED_AT.plusSeconds(30)));
        Paging paging = new Paging(0, CollectTools.DEFAULT_RUNS);
        given(runs.list(paging)).willReturn(new ResultPage<>(List.of(checked), paging, 1));

        ToolCallAssert.assertThat(mcp.call("runs_last")).containsJson("""
                [{"id": "r1", "cardCheck": {"provider": "anthropic", "judged": 40, "rejected": 25, "deferred": 5, "unanswered": 2,
                                            "outcome": "limit_time"}}]""");
    }

    @Test
    void runsLast_stepOfBuiltInRun_namesTheRun() {
        Run step = stored(RunFixture.evaluation(RunStage.RATING)
                .withBuiltInRunId("r7")
                .startedAt(STARTED_AT)
                .withCounters(RunCounters.evaluation(3, 0, 0)));
        Paging paging = new Paging(0, CollectTools.DEFAULT_RUNS);
        given(runs.list(paging)).willReturn(new ResultPage<>(List.of(step), paging, 1));

        ToolCallAssert.assertThat(mcp.call("runs_last")).containsJson("""
                [{"id": "r1", "stage": "rating", "builtInRunId": "r7"}]""");
    }

    private static Run stored(RunFixture run) {
        return new FakeRunRepository().insert(run.build());
    }

    @Test
    void runsLast_limitOutOfRange_answersError() {
        ToolCallAssert.assertThat(mcp.call("runs_last", Map.of("limit", 51)))
                .isError("limit muss zwischen 1 und 50 liegen");
        verifyNoInteractions(runs);
    }
}
