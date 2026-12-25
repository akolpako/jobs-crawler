package io.github.akolpako.jobscrawler.adapter.in.rest.pipeline;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;

import io.github.akolpako.jobscrawler.adapter.in.rest.shared.ProblemAssert;
import io.github.akolpako.jobscrawler.adapter.in.rest.shared.RestSliceTest;
import io.github.akolpako.jobscrawler.application.fake.FixedCalendar;
import io.github.akolpako.jobscrawler.application.port.in.company.QueryCompaniesUseCase;
import io.github.akolpako.jobscrawler.application.port.in.evaluation.BuiltInStatus;
import io.github.akolpako.jobscrawler.application.port.in.evaluation.EndedBuiltInRun;
import io.github.akolpako.jobscrawler.application.port.in.pipeline.Funnel;
import io.github.akolpako.jobscrawler.application.port.in.pipeline.Pipeline;
import io.github.akolpako.jobscrawler.application.port.in.pipeline.PipelineUseCase;
import io.github.akolpako.jobscrawler.application.port.in.pipeline.Stats;
import io.github.akolpako.jobscrawler.application.port.in.pipeline.StatsUseCase;
import io.github.akolpako.jobscrawler.application.port.in.shared.PipelineCalendar;
import io.github.akolpako.jobscrawler.application.port.out.collect.SourceBadge;
import io.github.akolpako.jobscrawler.domain.model.AiTask;
import io.github.akolpako.jobscrawler.domain.model.ProviderKind;
import io.github.akolpako.jobscrawler.domain.run.FailedTask;
import io.github.akolpako.jobscrawler.domain.run.RunStage;
import io.github.akolpako.jobscrawler.domain.run.StopReason;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.test.web.servlet.assertj.MockMvcTester;

@RestSliceTest
class PipelineControllerTest {

    private static final Instant HALF_PAST_MIDNIGHT_16_NOV_ZURICH = Instant.parse("2026-11-15T23:30:00Z");
    private static final Funnel NO_FUNNEL = new Funnel(List.of());
    private static final BuiltInStatus NOTHING_WAITS = new BuiltInStatus(
            BuiltInStatus.State.IDLE,
            null,
            null,
            0,
            null,
            null,
            0,
            BuiltInStatus.Blocker.NOTHING_WAITS,
            null,
            null,
            null);

    @Autowired
    private MockMvcTester mvc;

    @Autowired
    private PipelineCalendar calendar;

    @Autowired
    private PipelineUseCase pipeline;

    @Autowired
    private StatsUseCase stats;

    @Autowired
    private QueryCompaniesUseCase companies;

    @BeforeEach
    void standTheCalendar() {
        new FixedCalendar(HALF_PAST_MIDNIGHT_16_NOV_ZURICH, FixedCalendar.ZURICH).stub(calendar);
    }

    @Test
    void pipeline_stagesAndAttention_returnsThemWithCommonFields() {
        Map<String, Integer> byGroup = new LinkedHashMap<>();
        byGroup.put("green", 2);
        byGroup.put("yellow", 1);
        Map<String, Integer> ratedByGroup = new LinkedHashMap<>();
        ratedByGroup.put("green", 4);
        ratedByGroup.put("watch", 1);
        given(pipeline.pipeline())
                .willReturn(new Pipeline(
                        new Pipeline.Collect(
                                true,
                                null,
                                false,
                                List.of(new Pipeline.CollectingSource(
                                        "jobsch", new SourceBadge("jobs.ch", "J", "#e30613"))),
                                false,
                                4,
                                HALF_PAST_MIDNIGHT_16_NOV_ZURICH,
                                7,
                                1,
                                3),
                        new Pipeline.Evaluate(
                                false, false, 3, 2, 0, null, 6, Map.of("language", 6), ratedByGroup, NOTHING_WAITS),
                        new Pipeline.ReviewStage(byGroup, 1, 9, 0, 2),
                        new Pipeline.Prepare(3, 1),
                        new Pipeline.Applied(5, 2),
                        List.of(
                                new Pipeline.RunFailed(
                                        "r1", RunStage.COLLECT, "jobsch", "boom", HALF_PAST_MIDNIGHT_16_NOV_ZURICH),
                                new Pipeline.AgentQueue(5),
                                new Pipeline.DuplicatesWaiting(2)),
                        12,
                        NO_FUNNEL));

        assertThat(mvc.get().uri("/api/pipeline")).hasStatusOk().bodyJson().isLenientlyEqualTo("""
                {"collect": {"key": "collect", "running": true, "problem": false, "waitingForUser": 0,
                             "waitingForAgent": null,
                             "sources": [{"source": "jobsch",
                                          "badge": {"name": "jobs.ch", "letter": "J", "color": "#e30613"}}],
                             "waitingForText": 4, "lastRunAt": "2026-11-15T23:30:00Z", "titleRejected": 7,
                             "companyBlocked": 1, "merged": 3},
                 "evaluate": {"key": "evaluate", "waitingForAgent": 5, "waitingForFilter": 3,
                              "waitingForRating": 2, "lastSubmittedAt": null, "filtered": 6,
                              "filteredByCriterion": {"language": 6}, "rated": 5,
                              "ratedByGroup": {"green": 4, "watch": 1}},
                 "review": {"key": "review", "waitingForUser": 5, "byGroup": {"green": 2, "yellow": 1}, "watched": 1,
                            "rejected": 9, "duplicates": 2},
                 "prepare": {"key": "prepare", "waitingForUser": 3, "waitingForAgent": null, "closed": 1},
                 "applied": {"key": "applied", "total": 5, "thisMonth": 2},
                 "openVacancies": 12,
                 "attention": [{"kind": "run_failed", "runId": "r1", "stage": "collect", "source": "jobsch",
                                "error": "boom", "at": "2026-11-15T23:30:00Z"},
                               {"kind": "agent_queue", "waiting": 5},
                               {"kind": "duplicates_waiting", "waiting": 2}]}""");
        assertThat(mvc.get().uri("/api/pipeline"))
                .bodyJson()
                .extractingPath("$.prepare")
                .asMap()
                .containsOnlyKeys("key", "running", "problem", "waitingForUser", "waitingForAgent", "closed");
    }

    @Test
    void pipeline_funnel_givesStepsWithBranchesAndWhetherTheyWait() {
        given(pipeline.pipeline())
                .willReturn(new Pipeline(
                        new Pipeline.Collect(false, null, false, List.of(), false, 0, null, 0, 0, 0),
                        new Pipeline.Evaluate(false, false, 0, 0, 0, null, 0, Map.of(), Map.of(), NOTHING_WAITS),
                        new Pipeline.ReviewStage(Map.of(), 0, 0, 0, 0),
                        new Pipeline.Prepare(0, 0),
                        new Pipeline.Applied(0, 0),
                        List.of(),
                        0,
                        new Funnel(List.of(
                                new Funnel.Step(
                                        Funnel.StepKey.FOUND,
                                        9,
                                        List.of(
                                                new Funnel.Branch(Funnel.BranchKey.PENDING, 3),
                                                new Funnel.Branch(Funnel.BranchKey.TITLE_REJECTED, 4))),
                                new Funnel.Step(Funnel.StepKey.LOADED, 2, List.of())))));

        assertThat(mvc.get().uri("/api/pipeline")).hasStatusOk().bodyJson().isLenientlyEqualTo("""
                {"funnel": [{"key": "found", "count": 9,
                             "branches": [{"key": "pending", "count": 3, "waiting": true},
                                          {"key": "title_rejected", "count": 4, "waiting": false}]},
                            {"key": "loaded", "count": 2, "branches": []}]}""");
    }

    @Test
    void pipeline_blockedSource_givesBlocksInARowAndEndOfCooldown() {
        given(pipeline.pipeline())
                .willReturn(new Pipeline(
                        new Pipeline.Collect(
                                false, null, false, List.of(), true, 0, HALF_PAST_MIDNIGHT_16_NOV_ZURICH, 0, 0, 0),
                        new Pipeline.Evaluate(false, false, 0, 0, 0, null, 0, Map.of(), Map.of(), NOTHING_WAITS),
                        new Pipeline.ReviewStage(Map.of(), 0, 0, 0, 0),
                        new Pipeline.Prepare(0, 0),
                        new Pipeline.Applied(0, 0),
                        List.of(new Pipeline.SourceBlocked(
                                "linkedin",
                                "LinkedIn",
                                "r2",
                                HALF_PAST_MIDNIGHT_16_NOV_ZURICH,
                                2,
                                Instant.parse("2026-11-16T12:31:00Z"))),
                        0,
                        NO_FUNNEL));

        assertThat(mvc.get().uri("/api/pipeline")).hasStatusOk().bodyJson().isLenientlyEqualTo("""
                {"attention": [{"kind": "source_blocked", "source": "linkedin", "name": "LinkedIn", "runId": "r2",
                                "at": "2026-11-15T23:30:00Z", "blockedInARow": 2,
                                "coolingUntil": "2026-11-16T12:31:00Z"}]}""");
    }

    @Test
    void pipeline_placesWaiting_givesBothCounts() {
        given(pipeline.pipeline())
                .willReturn(new Pipeline(
                        new Pipeline.Collect(
                                false, null, false, List.of(), false, 0, HALF_PAST_MIDNIGHT_16_NOV_ZURICH, 0, 0, 0),
                        new Pipeline.Evaluate(false, false, 0, 0, 0, null, 0, Map.of(), Map.of(), NOTHING_WAITS),
                        new Pipeline.ReviewStage(Map.of(), 0, 0, 0, 0),
                        new Pipeline.Prepare(0, 0),
                        new Pipeline.Applied(0, 0),
                        List.of(new Pipeline.PlacesWaiting(3, 1)),
                        0,
                        NO_FUNNEL));

        assertThat(mvc.get().uri("/api/pipeline")).hasStatusOk().bodyJson().isLenientlyEqualTo("""
                {"attention": [{"kind": "places_waiting", "unrecognisedPlaces": 3, "duplicatePlaces": 1,
                                "waiting": null}]}""");
    }

    @Test
    void pipeline_closedInPreparationAtRenamedCompany_namesTheCompanyRecord() {
        given(pipeline.pipeline())
                .willReturn(new Pipeline(
                        new Pipeline.Collect(
                                false, null, false, List.of(), false, 0, HALF_PAST_MIDNIGHT_16_NOV_ZURICH, 0, 0, 0),
                        new Pipeline.Evaluate(false, false, 0, 0, 0, null, 0, Map.of(), Map.of(), NOTHING_WAITS),
                        new Pipeline.ReviewStage(Map.of(), 0, 0, 0, 0),
                        new Pipeline.Prepare(0, 0),
                        new Pipeline.Applied(0, 0),
                        List.of(new Pipeline.ClosedInPreparation(
                                "v1",
                                "company-1",
                                "Example AG",
                                "Senior Software Engineer",
                                HALF_PAST_MIDNIGHT_16_NOV_ZURICH)),
                        0,
                        NO_FUNNEL));
        given(companies.namesOf(Set.of("company-1"))).willReturn(Map.of("company-1", "Gelbe Post AG"));

        assertThat(mvc.get().uri("/api/pipeline")).hasStatusOk().bodyJson().isLenientlyEqualTo("""
                {"attention": [{"kind": "closed_in_preparation", "vacancyId": "v1", "company": "Gelbe Post AG",
                                "role": "Senior Software Engineer"}]}""");
    }

    @Test
    void pipeline_proposalsWaiting_givesTheirCount() {
        given(pipeline.pipeline())
                .willReturn(new Pipeline(
                        new Pipeline.Collect(
                                false, null, false, List.of(), false, 0, HALF_PAST_MIDNIGHT_16_NOV_ZURICH, 0, 0, 0),
                        new Pipeline.Evaluate(false, false, 0, 0, 0, null, 0, Map.of(), Map.of(), NOTHING_WAITS),
                        new Pipeline.ReviewStage(Map.of(), 0, 0, 0, 0),
                        new Pipeline.Prepare(0, 0),
                        new Pipeline.Applied(0, 0),
                        List.of(new Pipeline.ProposalsWaiting(2)),
                        0,
                        NO_FUNNEL));

        assertThat(mvc.get().uri("/api/pipeline")).hasStatusOk().bodyJson().isLenientlyEqualTo("""
                {"attention": [{"kind": "proposals_waiting", "waiting": 2}]}""");
    }

    @Test
    void pipeline_sourceAnsweredEmpty_givesItsRun() {
        given(pipeline.pipeline())
                .willReturn(new Pipeline(
                        new Pipeline.Collect(
                                false, null, false, List.of(), true, 0, HALF_PAST_MIDNIGHT_16_NOV_ZURICH, 0, 0, 0),
                        new Pipeline.Evaluate(false, false, 0, 0, 0, null, 0, Map.of(), Map.of(), NOTHING_WAITS),
                        new Pipeline.ReviewStage(Map.of(), 0, 0, 0, 0),
                        new Pipeline.Prepare(0, 0),
                        new Pipeline.Applied(0, 0),
                        List.of(new Pipeline.SourceEmpty(
                                "linkedin", "LinkedIn", "r3", HALF_PAST_MIDNIGHT_16_NOV_ZURICH)),
                        0,
                        NO_FUNNEL));

        assertThat(mvc.get().uri("/api/pipeline")).hasStatusOk().bodyJson().isLenientlyEqualTo("""
                {"attention": [{"kind": "source_empty", "source": "linkedin", "name": "LinkedIn", "runId": "r3",
                                "at": "2026-11-15T23:30:00Z", "blockedInARow": null}]}""");
    }

    @Test
    void pipeline_builtInStopping_givesItsRunAndNoStart() {
        given(pipeline.pipeline())
                .willReturn(new Pipeline(
                        new Pipeline.Collect(
                                false, null, false, List.of(), false, 0, HALF_PAST_MIDNIGHT_16_NOV_ZURICH, 0, 0, 0),
                        new Pipeline.Evaluate(
                                true,
                                false,
                                4,
                                0,
                                0,
                                null,
                                0,
                                Map.of(),
                                Map.of(),
                                new BuiltInStatus(
                                        BuiltInStatus.State.STOPPING,
                                        "r7",
                                        HALF_PAST_MIDNIGHT_16_NOV_ZURICH,
                                        24,
                                        new BigDecimal("0.31"),
                                        new BigDecimal("2.00"),
                                        0,
                                        null,
                                        null,
                                        null,
                                        null)),
                        new Pipeline.ReviewStage(Map.of(), 0, 0, 0, 0),
                        new Pipeline.Prepare(0, 0),
                        new Pipeline.Applied(0, 0),
                        List.of(),
                        0,
                        NO_FUNNEL));

        assertThat(mvc.get().uri("/api/pipeline")).hasStatusOk().bodyJson().isLenientlyEqualTo("""
                {"evaluate": {"running": true,
                              "builtIn": {"state": "stopping", "runId": "r7", "startedAt": "2026-11-15T23:30:00Z",
                                          "taken": 24, "costUsd": 0.31, "costLimitUsd": 2.00, "skipped": 0, "canStart": false,
                                          "blockedBy": null}}}""");
    }

    @Test
    void pipeline_builtInIdleWithoutKey_givesBlocker() {
        given(pipeline.pipeline())
                .willReturn(new Pipeline(
                        new Pipeline.Collect(
                                false, null, false, List.of(), false, 0, HALF_PAST_MIDNIGHT_16_NOV_ZURICH, 0, 0, 0),
                        new Pipeline.Evaluate(
                                false,
                                false,
                                4,
                                0,
                                0,
                                null,
                                0,
                                Map.of(),
                                Map.of(),
                                new BuiltInStatus(
                                        BuiltInStatus.State.IDLE,
                                        null,
                                        null,
                                        0,
                                        null,
                                        null,
                                        0,
                                        BuiltInStatus.Blocker.KEY_MISSING,
                                        null,
                                        null,
                                        null)),
                        new Pipeline.ReviewStage(Map.of(), 0, 0, 0, 0),
                        new Pipeline.Prepare(0, 0),
                        new Pipeline.Applied(0, 0),
                        List.of(),
                        0,
                        NO_FUNNEL));

        assertThat(mvc.get().uri("/api/pipeline")).hasStatusOk().bodyJson().isLenientlyEqualTo("""
                {"evaluate": {"builtIn": {"state": "idle", "runId": null, "canStart": false,
                                          "blockedBy": "key_missing"}}}""");
    }

    @ParameterizedTest
    @CsvSource({"BY_AGENT, , by_agent, null", "TASK_WITHOUT_MODEL, RATING, task_without_model, '\"rating\"'"})
    void pipeline_evaluationBlocked_namesTheBlockerAndTheTask(
            BuiltInStatus.Blocker blocker, @Nullable AiTask task, String key, String taskKey) {
        given(pipeline.pipeline())
                .willReturn(new Pipeline(
                        new Pipeline.Collect(
                                false, null, false, List.of(), false, 0, HALF_PAST_MIDNIGHT_16_NOV_ZURICH, 0, 0, 0),
                        new Pipeline.Evaluate(
                                false,
                                false,
                                4,
                                0,
                                0,
                                null,
                                0,
                                Map.of(),
                                Map.of(),
                                new BuiltInStatus(
                                        BuiltInStatus.State.IDLE,
                                        null,
                                        null,
                                        0,
                                        null,
                                        null,
                                        0,
                                        blocker,
                                        null,
                                        task,
                                        null)),
                        new Pipeline.ReviewStage(Map.of(), 0, 0, 0, 0),
                        new Pipeline.Prepare(0, 0),
                        new Pipeline.Applied(0, 0),
                        List.of(),
                        0,
                        NO_FUNNEL));

        assertThat(mvc.get().uri("/api/pipeline")).hasStatusOk().bodyJson().isLenientlyEqualTo("""
                {"evaluate": {"builtIn": {"state": "idle", "canStart": false,
                                          "blockedBy": "%s", "taskWithoutModel": %s}}}""".formatted(
                        key, taskKey));
    }

    @Test
    void pipeline_builtInIdleAfterRun_givesLastEndedAndUnpricedModel() {
        given(pipeline.pipeline())
                .willReturn(new Pipeline(
                        new Pipeline.Collect(
                                false, null, false, List.of(), false, 0, HALF_PAST_MIDNIGHT_16_NOV_ZURICH, 0, 0, 0),
                        new Pipeline.Evaluate(
                                false,
                                false,
                                4,
                                0,
                                0,
                                null,
                                0,
                                Map.of(),
                                Map.of(),
                                new BuiltInStatus(
                                        BuiltInStatus.State.IDLE,
                                        null,
                                        null,
                                        0,
                                        null,
                                        null,
                                        0,
                                        BuiltInStatus.Blocker.PRICE_UNKNOWN,
                                        "claude-new-6",
                                        null,
                                        new EndedBuiltInRun(
                                                "r9",
                                                HALF_PAST_MIDNIGHT_16_NOV_ZURICH,
                                                17,
                                                new BigDecimal("0.38"),
                                                StopReason.DONE))),
                        new Pipeline.ReviewStage(Map.of(), 0, 0, 0, 0),
                        new Pipeline.Prepare(0, 0),
                        new Pipeline.Applied(0, 0),
                        List.of(),
                        0,
                        NO_FUNNEL));

        assertThat(mvc.get().uri("/api/pipeline")).hasStatusOk().bodyJson().isLenientlyEqualTo("""
                {"evaluate": {"builtIn": {"state": "idle", "blockedBy": "price_unknown",
                                          "unpricedModel": "claude-new-6",
                                          "lastEnded": {"runId": "r9", "finishedAt": "2026-11-15T23:30:00Z",
                                                        "evaluated": 17, "costUsd": 0.38,
                                                        "stopReason": "done"}}}}""");
    }

    @Test
    void pipeline_builtInFailed_givesReasonAndError() {
        given(pipeline.pipeline())
                .willReturn(new Pipeline(
                        new Pipeline.Collect(
                                false, null, false, List.of(), false, 0, HALF_PAST_MIDNIGHT_16_NOV_ZURICH, 0, 0, 0),
                        new Pipeline.Evaluate(true, true, 0, 0, 0, null, 0, Map.of(), Map.of(), NOTHING_WAITS),
                        new Pipeline.ReviewStage(Map.of(), 0, 0, 0, 0),
                        new Pipeline.Prepare(0, 0),
                        new Pipeline.Applied(0, 0),
                        List.of(new Pipeline.EvaluationFailed(
                                "r8",
                                StopReason.MODEL_UNAVAILABLE,
                                "No model of the tier balanced is available to the key of Anthropic",
                                HALF_PAST_MIDNIGHT_16_NOV_ZURICH,
                                new FailedTask(AiTask.RATING, ProviderKind.ANTHROPIC, "Claude Opus 5.5"))),
                        0,
                        NO_FUNNEL));

        assertThat(mvc.get().uri("/api/pipeline")).hasStatusOk().bodyJson().isLenientlyEqualTo("""
                {"attention": [{"kind": "evaluation_failed", "runId": "r8", "reason": "model_unavailable",
                                "error": "No model of the tier balanced is available to the key of Anthropic",
                                "at": "2026-11-15T23:30:00Z", "stage": null,
                                "failedTask": {"task": "rating", "provider": "anthropic",
                                               "model": "Claude Opus 5.5"}}]}""");
    }

    @Test
    void stats_noPeriod_takesLastSevenDaysInZurich() {
        given(stats.stats(LocalDate.of(2026, 11, 10), LocalDate.of(2026, 11, 16)))
                .willReturn(new Stats(
                        LocalDate.of(2026, 11, 10),
                        LocalDate.of(2026, 11, 16),
                        20,
                        2,
                        15,
                        8,
                        7,
                        6,
                        3,
                        2,
                        1,
                        4,
                        new Stats.Funnel(20, 16, 15, 8, 3, 1),
                        List.of(new Stats.Reason("consulting", "Consulting", 2))));

        assertThat(mvc.get().uri("/api/stats")).hasStatusOk().bodyJson().isStrictlyEqualTo("""
                {"from": "2026-11-10", "to": "2026-11-16", "found": 20, "merged": 2, "fetched": 15, "passedFilters": 8,
                 "filteredOut": 7, "cardFiltered": 6, "shortlisted": 3, "rejected": 2, "applied": 1, "appliedTotal": 4,
                 "funnel": {"found": 20, "passedTitle": 16, "fetched": 15, "passedFilters": 8, "shortlisted": 3,
                            "applied": 1},
                 "rejectReasons": [{"key": "consulting", "label": "Consulting", "count": 2}]}""");
    }

    @Test
    void stats_period_passesIt() {
        LocalDate from = LocalDate.of(2026, 11, 1);
        LocalDate to = LocalDate.of(2026, 11, 30);
        given(stats.stats(from, to))
                .willReturn(new Stats(
                        from, to, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, new Stats.Funnel(0, 0, 0, 0, 0, 0), List.of()));

        mvc.get().uri("/api/stats?from=2026-11-01&to=2026-11-30").exchange();

        verify(stats).stats(from, to);
    }

    @Test
    void stats_fromAfterTo_returnsBadRequest() {
        ProblemAssert.assertThat(mvc.get().uri("/api/stats?from=2026-11-30&to=2026-11-01"))
                .isProblem(HttpStatus.BAD_REQUEST, "from must not be after to");
        verifyNoInteractions(stats);
    }

    @Test
    void stats_badDate_returnsBadRequest() {
        ProblemAssert.assertThat(mvc.get().uri("/api/stats?from=yesterday"))
                .isProblem(HttpStatus.BAD_REQUEST, "from must be an ISO date such as 2026-11-15");
    }
}
