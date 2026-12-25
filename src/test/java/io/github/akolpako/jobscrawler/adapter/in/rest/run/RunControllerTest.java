package io.github.akolpako.jobscrawler.adapter.in.rest.run;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.params.provider.Arguments.arguments;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.verify;

import io.github.akolpako.jobscrawler.adapter.in.rest.shared.ProblemAssert;
import io.github.akolpako.jobscrawler.adapter.in.rest.shared.RestSliceTest;
import io.github.akolpako.jobscrawler.application.fake.FakeRunRepository;
import io.github.akolpako.jobscrawler.application.port.in.collect.CollectCommand;
import io.github.akolpako.jobscrawler.application.port.in.collect.CollectUseCase;
import io.github.akolpako.jobscrawler.application.port.in.collect.CollectionInProgressException;
import io.github.akolpako.jobscrawler.application.port.in.config.UnknownSourceException;
import io.github.akolpako.jobscrawler.application.port.in.run.QueryRunsUseCase;
import io.github.akolpako.jobscrawler.application.port.in.run.RunRequests;
import io.github.akolpako.jobscrawler.application.port.in.shared.SettingsNotConfiguredException;
import io.github.akolpako.jobscrawler.application.port.out.shared.Paging;
import io.github.akolpako.jobscrawler.application.port.out.shared.ResultPage;
import io.github.akolpako.jobscrawler.domain.fixture.NextAttemptFixture;
import io.github.akolpako.jobscrawler.domain.fixture.RunFixture;
import io.github.akolpako.jobscrawler.domain.fixture.RunTasksFixture;
import io.github.akolpako.jobscrawler.domain.fixture.SourceRequestFixture;
import io.github.akolpako.jobscrawler.domain.model.AiTask;
import io.github.akolpako.jobscrawler.domain.model.TaskProblem;
import io.github.akolpako.jobscrawler.domain.run.BuiltInCounters;
import io.github.akolpako.jobscrawler.domain.run.CardCheckOutcome;
import io.github.akolpako.jobscrawler.domain.run.NextRun;
import io.github.akolpako.jobscrawler.domain.run.RefusedVacancy;
import io.github.akolpako.jobscrawler.domain.run.RequestOutcome;
import io.github.akolpako.jobscrawler.domain.run.Run;
import io.github.akolpako.jobscrawler.domain.run.RunCounters;
import io.github.akolpako.jobscrawler.domain.run.RunMark;
import io.github.akolpako.jobscrawler.domain.run.RunRefusal;
import io.github.akolpako.jobscrawler.domain.run.RunRefusalKey;
import io.github.akolpako.jobscrawler.domain.run.RunSnapshot;
import io.github.akolpako.jobscrawler.domain.run.RunStage;
import io.github.akolpako.jobscrawler.domain.run.RunState;
import io.github.akolpako.jobscrawler.domain.run.RunStatus;
import io.github.akolpako.jobscrawler.domain.run.RunTrigger;
import io.github.akolpako.jobscrawler.domain.run.SourceRequest;
import io.github.akolpako.jobscrawler.domain.shared.IllegalTransitionException;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.MethodSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.assertj.MockMvcTester;
import org.springframework.test.web.servlet.assertj.MvcTestResult;

@RestSliceTest
class RunControllerTest {

    private static final Instant STARTED_AT = Instant.parse("2026-11-14T08:00:00Z");
    private static final Instant FINISHED_AT = Instant.parse("2026-11-14T08:10:00Z");
    private static final Run FINISHED = Run.restore(new RunSnapshot(
            "r1",
            RunStage.COLLECT,
            "jobsch",
            false,
            "launch-1",
            RunTrigger.SCHEDULE,
            new RunState.Finished(RunStatus.OK, FINISHED_AT),
            new RunCounters(40, 12, 3, 9, 7, 25, 0, 4, 0, 0, null),
            Set.of(RunMark.LIMIT),
            List.of("Text of a2: jobs.ch answered 503"),
            STARTED_AT,
            null,
            null,
            null,
            null,
            null,
            null,
            null,
            null,
            3L,
            List.of()));
    private static final String FINISHED_JSON = """
            {"id": "r1", "stage": "collect", "source": "jobsch", "dryRun": false, "launchId": "launch-1",
             "trigger": "schedule", "status": "ok", "stopRequested": false,
             "counters": {"found": 40, "new": 12, "titleRejected": 3, "saved": 9, "fetched": 7, "requests": 25,
                          "closed": 0, "merged": 4, "taken": 0, "submitted": 0, "rejected": null},
             "marks": ["limit"], "errors": ["Text of a2: jobs.ch answered 503"],
             "startedAt": "2026-11-14T08:00:00Z", "finishedAt": "2026-11-14T08:10:00Z",
             "refusal": null, "model": null, "builtInRunId": null, "builtIn": null, "cvAdvice": null,
             "cardCheck": null, "pause": null}""";

    @Autowired
    private MockMvcTester mvc;

    @Autowired
    private QueryRunsUseCase runs;

    @Autowired
    private CollectUseCase collect;

    private static Run paused(String id, NextRun next) {
        return Run.restore(new RunSnapshot(
                id,
                RunStage.COLLECT,
                "jobsch",
                false,
                "launch-1",
                RunTrigger.MANUAL,
                new RunState.Paused(FINISHED_AT, next, 360),
                RunCounters.ZERO,
                Set.of(RunMark.SKIPPED),
                List.of("The source is skipped"),
                STARTED_AT,
                null,
                null,
                null,
                null,
                null,
                null,
                null,
                null,
                1L,
                List.of()));
    }

    static Stream<Arguments> pausedRuns() {
        return Stream.of(
                arguments(new NextRun.Interval(FINISHED_AT), """
                        {"reason": "interval", "allowedFrom": "2026-11-14T08:10:00Z", "minIntervalMinutes": 360,
                         "blockedInARow": null}"""),
                arguments(new NextRun.Blocked(FINISHED_AT, 2, 3), """
                        {"reason": "blocked", "allowedFrom": "2026-11-14T08:10:00Z", "minIntervalMinutes": 360,
                         "blockedInARow": 2}"""));
    }

    @ParameterizedTest
    @MethodSource("pausedRuns")
    void get_pausedRun_saysWhyItWasSkipped(NextRun next, String pause) {
        given(runs.find("r2")).willReturn(Optional.of(paused("r2", next)));

        assertThat(mvc.get().uri("/api/runs/r2"))
                .hasStatusOk()
                .bodyJson()
                .isLenientlyEqualTo("{\"status\": \"failed\", \"marks\": [\"skipped\"], \"pause\": " + pause + "}");
    }

    @ParameterizedTest
    @CsvSource({"true", "false"})
    void start_forceGiven_passesItOn(boolean force) {
        CollectCommand command = new CollectCommand("jobsch", false, RunTrigger.MANUAL, force);
        given(collect.start(command)).willReturn(List.of("r1"));

        assertThat(mvc.post()
                        .uri("/api/runs")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"source\": \"jobsch\", \"force\": " + force + "}"))
                .hasStatus(HttpStatus.ACCEPTED);
        verify(collect).start(command);
    }

    @Test
    void list_storedRuns_returnsPageOfRuns() {
        Paging paging = new Paging(0, RunController.PAGE_SIZE);
        given(runs.list(paging)).willReturn(new ResultPage<>(List.of(FINISHED), paging, 1));

        assertThat(mvc.get().uri("/api/runs"))
                .hasStatusOk()
                .bodyJson()
                .isStrictlyEqualTo("{\"items\": [" + FINISHED_JSON + "], \"page\": 0, \"size\": 50, \"total\": 1}");
    }

    @Test
    void list_collectStage_returnsLaunchesWithTheirRuns() {
        Paging paging = new Paging(0, RunController.PAGE_SIZE);
        Run failed = Run.restore(new RunSnapshot(
                "r3",
                RunStage.COLLECT,
                "linkedin",
                false,
                "launch-1",
                RunTrigger.SCHEDULE,
                new RunState.Finished(RunStatus.FAILED, FINISHED_AT.plusSeconds(60)),
                RunCounters.ZERO,
                Set.of(RunMark.BLOCKED),
                List.of("blocked"),
                STARTED_AT,
                null,
                null,
                new RunRefusal(2, 14, List.of("Retry-After", "X-Li-Uuid"), 2),
                null,
                null,
                null,
                null,
                null,
                2L,
                List.of(SourceRequestFixture.create()
                        .withN(2)
                        .answered(999, RequestOutcome.BLOCKED)
                        .build())));
        given(runs.launches(paging)).willReturn(new ResultPage<>(List.of(List.of(FINISHED, failed)), paging, 1));

        assertThat(mvc.get().uri("/api/runs?stage=collect"))
                .hasStatusOk()
                .bodyJson()
                .isLenientlyEqualTo("""
                {"items": [{"launchId": "launch-1", "trigger": "schedule", "status": "failed", "dryRun": false,
                            "startedAt": "2026-11-14T08:00:00Z", "finishedAt": "2026-11-14T08:11:00Z",
                            "runs": [{"id": "r1", "refusal": null},
                                     {"id": "r3", "status": "failed",
                                      "refusal": {"request": 2, "secondsFromStart": 14,
                                                  "headers": ["Retry-After", "X-Li-Uuid"],
                                                  "searchPage": 2, "status": 999}}]}],
                 "total": 1}""");
    }

    @Test
    void list_collectStageOldRunStillRunning_isItsOwnManualLaunch() {
        Paging paging = new Paging(0, RunController.PAGE_SIZE);
        Run old = Run.restore(new RunSnapshot(
                "r4",
                RunStage.COLLECT,
                "jobsch",
                false,
                null,
                null,
                RunState.RUNNING,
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
                null,
                0L,
                List.of()));
        given(runs.launches(paging)).willReturn(new ResultPage<>(List.of(List.of(old)), paging, 1));

        assertThat(mvc.get().uri("/api/runs?stage=collect"))
                .hasStatusOk()
                .bodyJson()
                .isLenientlyEqualTo("""
                {"items": [{"launchId": "r4", "trigger": "manual", "status": "running", "finishedAt": null}]}""");
    }

    @Test
    void list_filterStage_returnsEvaluationRunsWithTheirCounters() {
        Paging paging = new Paging(0, RunController.PAGE_SIZE);
        Run filter = Run.restore(new RunSnapshot(
                "r5",
                RunStage.FILTER,
                null,
                false,
                null,
                null,
                new RunState.Finished(RunStatus.OK, FINISHED_AT),
                RunCounters.evaluation(10, 8, 3),
                Set.of(),
                List.of(),
                STARTED_AT,
                FINISHED_AT,
                null,
                null,
                "claude-haiku-5-5",
                null,
                null,
                null,
                null,
                4L,
                List.of()));
        given(runs.list(RunStage.FILTER, paging)).willReturn(new ResultPage<>(List.of(filter), paging, 1));

        assertThat(mvc.get().uri("/api/runs?stage=filter"))
                .hasStatusOk()
                .bodyJson()
                .isLenientlyEqualTo("""
                {"items": [{"id": "r5", "stage": "filter", "source": null, "launchId": null, "trigger": null,
                            "counters": {"taken": 10, "submitted": 8, "rejected": 3}, "model": "claude-haiku-5-5"}]}""");
    }

    @Test
    void list_ratingStepOfBuiltInRun_namesTheRun() {
        Paging paging = new Paging(0, RunController.PAGE_SIZE);
        Run rating = Run.restore(new RunSnapshot(
                "r6",
                RunStage.RATING,
                null,
                false,
                null,
                null,
                RunState.RUNNING,
                RunCounters.evaluation(3, 0, 0),
                Set.of(),
                List.of(),
                STARTED_AT,
                null,
                null,
                null,
                "claude-sonnet-5-5",
                "r7",
                null,
                null,
                null,
                1L,
                List.of()));
        given(runs.list(RunStage.RATING, paging)).willReturn(new ResultPage<>(List.of(rating), paging, 1));

        assertThat(mvc.get().uri("/api/runs?stage=rating"))
                .hasStatusOk()
                .bodyJson()
                .isLenientlyEqualTo("""
                {"items": [{"id": "r6", "stage": "rating", "builtInRunId": "r7"}]}""");
    }

    @Test
    void list_unknownStage_returnsBadRequest() {
        ProblemAssert.assertThat(mvc.get().uri("/api/runs?stage=apply"))
                .isProblem(HttpStatus.BAD_REQUEST, "Unknown stage 'apply'");
    }

    @Test
    void list_negativePage_returnsBadRequest() {
        ProblemAssert.assertThat(mvc.get().uri("/api/runs?page=-1"))
                .isProblem(HttpStatus.BAD_REQUEST, "page must not be negative");
    }

    @Test
    void get_runningRun_hasNoFinishedAt() {
        Run running = Run.restore(new RunSnapshot(
                "r2",
                RunStage.COLLECT,
                "jobsch",
                true,
                "launch-2",
                RunTrigger.MANUAL,
                RunState.RUNNING,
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
                null,
                0L,
                List.of()));
        given(runs.find("r2")).willReturn(Optional.of(running));

        assertThat(mvc.get().uri("/api/runs/r2")).hasStatusOk().bodyJson().isLenientlyEqualTo("""
                {"id": "r2", "dryRun": true, "status": "running", "finishedAt": null}""");
    }

    @Test
    void get_collectRunWithCardCheck_givesItsModelUsageCountsAndOutcome() {
        Run run = RunFixture.collect()
                .withCardModel("claude-haiku-5-5")
                .withUsage("claude-haiku-5-5", "0.04")
                .withCardCounters(40, 25, 5, 2)
                .withCardOutcome(CardCheckOutcome.LIMIT_CARDS)
                .build();
        given(runs.find("r1")).willReturn(Optional.of(new FakeRunRepository().insert(run)));

        assertThat(mvc.get().uri("/api/runs/r1")).hasStatusOk().bodyJson().isLenientlyEqualTo("""
                {"cardCheck": {"provider": "anthropic", "model": "claude-haiku-5-5",
                  "usage": [{"provider": "anthropic", "model": "claude-haiku-5-5",
                             "inputTokens": 1000, "outputTokens": 100, "cacheWriteTokens": 0,
                             "cacheReadTokens": 0, "webSearches": 0, "costUsd": 0.04}],
                  "costUsd": 0.04, "judged": 40, "rejected": 25, "deferred": 5, "unanswered": 2,
                  "outcome": "limit_cards"}}""");
    }

    @Test
    void get_builtInRun_givesWhatFallbackStandsInForAndNamesOfRefused() {
        Run run = RunFixture.builtIn()
                .withTasks(RunTasksFixture.create()
                        .with(AiTask.RATING, "claude-opus-5-5", "claude-sonnet-5-5")
                        .withProblem(AiTask.COMPANY_BRIEFS, TaskProblem.NO_WEB_SEARCH)
                        .build())
                .build();
        run.refused(new RefusedVacancy("vacancy-1", RunStage.FILTER, 2, "no verdict", "Java Engineer", null));
        given(runs.find("r1")).willReturn(Optional.of(new FakeRunRepository().insert(run)));

        assertThat(mvc.get().uri("/api/runs/r1")).hasStatusOk().bodyJson().isLenientlyEqualTo("""
                {"builtIn": {"small": "claude-haiku-5-5", "large": "claude-opus-5-5",
                             "smallFallback": false, "largeFallback": true,
                             "smallInsteadOf": null, "largeInsteadOf": "claude-sonnet-5-5",
                             "tasks": [
                               {"task": "hard_rules", "provider": "anthropic", "model": "claude-haiku-5-5",
                                "fallback": false, "insteadOf": null, "problem": null},
                               {"task": "rejection_check", "provider": "anthropic", "model": "claude-haiku-5-5",
                                "fallback": false, "insteadOf": null, "problem": null},
                               {"task": "rating", "provider": "anthropic", "model": "claude-opus-5-5",
                                "fallback": true, "insteadOf": "claude-sonnet-5-5", "problem": null},
                               {"task": "company_briefs", "provider": null, "model": null,
                                "fallback": false, "insteadOf": null, "problem": "no_web_search"}],
                             "refused": [{"vacancyId": "vacancy-1", "stage": "filter", "criteriaVersion": 2,
                                          "reason": "no verdict", "role": "Java Engineer", "company": null}]}}""");
    }

    @Test
    void get_builtInRunRatedWhatItPassed_countsEachVacancyOnce() {
        Run run = RunFixture.builtIn()
                .withStepCounters(new BuiltInCounters(4, 0, 0, 4, 0, 0, 0, 4, 0, 4))
                .build();
        given(runs.find("r1")).willReturn(Optional.of(new FakeRunRepository().insert(run)));

        assertThat(mvc.get().uri("/api/runs/r1")).hasStatusOk().bodyJson().isLenientlyEqualTo("""
                {"builtIn": {"passed": 4, "rated": 4, "evaluated": 4}}""");
    }

    @Test
    void get_builtInRunStoredWithFallbackButNoInsteadOf_givesTheFallback() {
        Run run = RunFixture.builtIn()
                .withTasks(RunTasksFixture.create()
                        .withFallback(AiTask.HARD_RULES, "claude-sonnet-5-5")
                        .build())
                .build();
        given(runs.find("r1")).willReturn(Optional.of(new FakeRunRepository().insert(run)));

        assertThat(mvc.get().uri("/api/runs/r1")).hasStatusOk().bodyJson().isLenientlyEqualTo("""
                {"builtIn": {"smallFallback": true, "largeFallback": false, "smallInsteadOf": null}}""");
    }

    @Test
    void get_storedRun_returnsAllFields() {
        given(runs.find("r1")).willReturn(Optional.of(FINISHED));

        assertThat(mvc.get().uri("/api/runs/r1")).hasStatusOk().bodyJson().isStrictlyEqualTo(FINISHED_JSON);
    }

    @Test
    void get_unknownId_returnsNotFound() {
        given(runs.find("r9")).willReturn(Optional.empty());

        ProblemAssert.assertThat(mvc.get().uri("/api/runs/r9")).isProblem(HttpStatus.NOT_FOUND, "No run r9");
    }

    @Test
    void stop_runningLaunch_isAcceptedWithTheLaunch() {
        given(collect.stop("launch-1"))
                .willReturn(launchOf(
                        RunFixture.collect().stopRequested(),
                        RunFixture.collect().withSource("linkedin").succeeded()));

        assertThat(mvc.post().uri("/api/runs/launches/launch-1/stop"))
                .hasStatus(HttpStatus.ACCEPTED)
                .bodyJson()
                .isLenientlyEqualTo("""
                {"launchId": "launch-1", "status": "running", "stopRequested": true,
                 "runs": [{"source": "jobsch", "status": "running", "stopRequested": true},
                          {"source": "linkedin", "status": "ok", "stopRequested": false}]}""");
    }

    @Test
    void stop_oneRunningSourceNotAsked_canBeAskedAgain() {
        given(collect.stop("launch-1"))
                .willReturn(launchOf(
                        RunFixture.collect().stopRequested(),
                        RunFixture.collect().withSource("linkedin")));

        assertThat(mvc.post().uri("/api/runs/launches/launch-1/stop"))
                .hasStatus(HttpStatus.ACCEPTED)
                .bodyJson()
                .isLenientlyEqualTo("""
                {"status": "running", "stopRequested": false}""");
    }

    private static Optional<List<Run>> launchOf(RunFixture... sources) {
        FakeRunRepository stored = new FakeRunRepository();
        return Optional.of(
                Stream.of(sources).map(source -> stored.insert(source.build())).toList());
    }

    @Test
    void stop_unknownLaunch_returnsNotFound() {
        given(collect.stop("launch-9")).willReturn(Optional.empty());

        ProblemAssert.assertThat(mvc.post().uri("/api/runs/launches/launch-9/stop"))
                .isProblem(HttpStatus.NOT_FOUND, "No run launch-9");
    }

    @Test
    void stop_endedLaunch_returnsConflict() {
        given(collect.stop("launch-1"))
                .willThrow(new IllegalTransitionException(RunRefusalKey.LAUNCH_NOT_RUNNING.with("launch-1")));

        ProblemAssert.assertThat(mvc.post().uri("/api/runs/launches/launch-1/stop"))
                .isProblem(HttpStatus.CONFLICT, "Launch launch-1 is not running any more");
    }

    @Test
    void start_noBody_collectsEveryEnabledSource() {
        given(collect.start(CollectCommand.ALL)).willReturn(List.of("r1", "r2"));

        assertThat(mvc.post().uri("/api/runs"))
                .hasStatus(HttpStatus.ACCEPTED)
                .bodyJson()
                .isStrictlyEqualTo("""
                {"runIds": ["r1", "r2"]}""");
    }

    @Test
    void start_sourceAndDryRun_passesThemToCollection() {
        mvc.post()
                .uri("/api/runs")
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                {"source": "jobsch", "dryRun": true}""")
                .exchange();

        verify(collect).start(new CollectCommand("jobsch", true));
    }

    @Test
    void start_collectionInProgress_returnsConflictWithRunIds() {
        given(collect.start(CollectCommand.ALL)).willThrow(new CollectionInProgressException(List.of("r1")));

        MvcTestResult result = mvc.post().uri("/api/runs").exchange();

        ProblemAssert.assertThat(result).isProblem(HttpStatus.CONFLICT, "A collection is already running: runs r1");
        assertThat(result).bodyJson().isLenientlyEqualTo("""
                {"runIds": ["r1"]}""");
    }

    @Test
    void start_unknownSource_returnsBadRequest() {
        given(collect.start(new CollectCommand("indeed", false))).willThrow(new UnknownSourceException("indeed"));

        ProblemAssert.assertThat(mvc.post()
                        .uri("/api/runs")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                {"source": "indeed"}"""))
                .isProblem(HttpStatus.BAD_REQUEST, "Unknown source 'indeed'");
    }

    @Test
    void start_settingsNotConfigured_returnsConflict() {
        given(collect.start(CollectCommand.ALL)).willThrow(new SettingsNotConfiguredException());

        ProblemAssert.assertThat(mvc.post().uri("/api/runs"))
                .isProblem(
                        HttpStatus.CONFLICT,
                        "Settings are not configured: finish the onboarding or import a config archive first");
    }

    @Test
    void requests_waitingRun_returnsThePageAndWhatItWaitsFor() {
        Paging paging = new Paging(0, RunController.REQUESTS_PAGE_SIZE);
        Instant readAt = STARTED_AT.plusSeconds(24);
        RunState waiting = new RunState.Running(
                NextAttemptFixture.create()
                        .ofSearch("java", "Zurich", 2)
                        .at(STARTED_AT.plusSeconds(120))
                        .build(),
                false);
        ResultPage<SourceRequest> page = new ResultPage<>(
                List.of(
                        SourceRequestFixture.create()
                                .withN(2)
                                .ofSearch("java", "Zurich", 2)
                                .sentAt(STARTED_AT.plusSeconds(3), 900)
                                .build(),
                        SourceRequestFixture.create()
                                .ofSearch("java", "Zurich", 1)
                                .sentAt(STARTED_AT, 700)
                                .withFound(10)
                                .build()),
                paging,
                2);
        given(runs.requests("r1", paging)).willReturn(Optional.of(new RunRequests(waiting, readAt, page)));

        assertThat(mvc.get().uri("/api/runs/r1/requests?page=0"))
                .hasStatusOk()
                .bodyJson()
                .isStrictlyEqualTo("""
                {"status": "running", "finishedAt": null,
                 "next": {"reason": "throttled", "at": "2026-11-14T08:02:00Z", "secondsLeft": 96,
                          "pauseSeconds": 120,
                          "endpoint": "search", "target": "page=2",
                          "search": {"keywords": "java", "location": "Zurich", "page": 2}, "attempt": 3},
                 "requests": {
                   "items": [{"n": 2, "endpoint": "search", "target": "page=2", "attempt": 1,
                              "sentAt": "2026-11-14T08:00:03Z", "ms": 900, "status": 429, "outcome": "throttled",
                              "fabric": "prod-lor1", "pop": "pop-ezh1", "retryAfter": null,
                              "setCookieNames": ["ccookie"],
                              "search": {"keywords": "java", "location": "Zurich", "page": 2}, "found": null},
                             {"n": 1, "endpoint": "search", "target": "page=1", "attempt": 1,
                              "sentAt": "2026-11-14T08:00:00Z", "ms": 700, "status": 200, "outcome": "ok",
                              "fabric": "prod-lor1", "pop": "pop-ezh1", "retryAfter": null,
                              "setCookieNames": ["ccookie"],
                              "search": {"keywords": "java", "location": "Zurich", "page": 1}, "found": 10}],
                   "page": 0, "size": 100, "total": 2}}""");
    }

    @Test
    void requests_endedRunWithoutRecord_returnsAnEmptyPageAndNoNext() {
        Paging paging = new Paging(0, RunController.REQUESTS_PAGE_SIZE);
        given(runs.requests("r1", paging))
                .willReturn(Optional.of(new RunRequests(
                        FINISHED.state(), FINISHED_AT.plusSeconds(60), new ResultPage<>(List.of(), paging, 0))));

        assertThat(mvc.get().uri("/api/runs/r1/requests"))
                .hasStatusOk()
                .bodyJson()
                .isStrictlyEqualTo("""
                {"status": "ok", "finishedAt": "2026-11-14T08:10:00Z", "next": null,
                 "requests": {"items": [], "page": 0, "size": 100, "total": 0}}""");
    }

    @Test
    void requests_unknownId_returnsNotFound() {
        given(runs.requests("r9", new Paging(0, RunController.REQUESTS_PAGE_SIZE)))
                .willReturn(Optional.empty());

        ProblemAssert.assertThat(mvc.get().uri("/api/runs/r9/requests")).isProblem(HttpStatus.NOT_FOUND, "No run r9");
    }

    @Test
    void requests_negativePage_returnsBadRequest() {
        ProblemAssert.assertThat(mvc.get().uri("/api/runs/r1/requests?page=-1"))
                .isProblem(HttpStatus.BAD_REQUEST, "page must not be negative");
    }
}
