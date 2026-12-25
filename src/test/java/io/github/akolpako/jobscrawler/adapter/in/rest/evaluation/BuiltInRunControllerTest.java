package io.github.akolpako.jobscrawler.adapter.in.rest.evaluation;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.BDDMockito.given;

import io.github.akolpako.jobscrawler.adapter.in.rest.shared.ProblemAssert;
import io.github.akolpako.jobscrawler.adapter.in.rest.shared.RestSliceTest;
import io.github.akolpako.jobscrawler.application.evaluation.BuiltInRefusal;
import io.github.akolpako.jobscrawler.application.fake.FakeRunRepository;
import io.github.akolpako.jobscrawler.application.port.in.evaluation.EvaluationRunningException;
import io.github.akolpako.jobscrawler.application.port.in.evaluation.RunBuiltInEvaluationUseCase;
import io.github.akolpako.jobscrawler.domain.fixture.RunFixture;
import io.github.akolpako.jobscrawler.domain.model.ModelRefusal;
import io.github.akolpako.jobscrawler.domain.run.Run;
import io.github.akolpako.jobscrawler.domain.shared.IllegalTransitionException;
import io.github.akolpako.jobscrawler.domain.shared.InvalidValueException;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.test.web.servlet.assertj.MockMvcTester;
import org.springframework.test.web.servlet.assertj.MvcTestResult;

@RestSliceTest
class BuiltInRunControllerTest {

    private static final Instant STARTED_AT = Instant.parse("2026-12-05T10:00:00Z");

    @Autowired
    private MockMvcTester mvc;

    @Autowired
    private RunBuiltInEvaluationUseCase builtIn;

    @Test
    void start_free_answersAcceptedWithRun() {
        given(builtIn.start()).willReturn("r1");

        assertThat(mvc.post().uri("/api/evaluation/runs"))
                .hasStatus(HttpStatus.ACCEPTED)
                .bodyJson()
                .isStrictlyEqualTo("""
                        {"runId": "r1"}""");
    }

    @Test
    void start_runGoes_answersConflictWithRunIds() {
        given(builtIn.start()).willThrow(new EvaluationRunningException(List.of("r1")));

        MvcTestResult result = mvc.post().uri("/api/evaluation/runs").exchange();

        ProblemAssert.assertThat(result)
                .isProblem(
                        HttpStatus.CONFLICT,
                        "An evaluation by the model is already running or an import holds it: runs r1");
        assertThat(result).bodyJson().extractingPath("$.runIds").asArray().containsExactly("r1");
    }

    @Test
    void start_nothingWaits_answersConflict() {
        given(builtIn.start()).willThrow(new IllegalTransitionException(BuiltInRefusal.NOTHING_WAITS.with()));

        ProblemAssert.assertThat(mvc.post().uri("/api/evaluation/runs").exchange())
                .isProblem(
                        HttpStatus.CONFLICT,
                        "Nothing waits for the evaluation: no vacancy to filter or rate and no place to recognise");
    }

    @Test
    void start_agentEvaluates_answersConflict() {
        given(builtIn.start()).willThrow(new IllegalTransitionException(BuiltInRefusal.BY_AGENT.with()));

        ProblemAssert.assertThat(mvc.post().uri("/api/evaluation/runs").exchange())
                .isProblem(
                        HttpStatus.CONFLICT,
                        "The evaluation is set to the agent: run /jobs evaluate in Claude Code, or switch it to the "
                                + "API in Settings → AI");
    }

    @Test
    void start_taskWithoutModel_answersBadRequestNamingTheTask() {
        given(builtIn.start()).willThrow(new InvalidValueException(ModelRefusal.TASK_WITHOUT_MODEL.with("Rating")));

        ProblemAssert.assertThat(mvc.post().uri("/api/evaluation/runs").exchange())
                .isProblem(
                        HttpStatus.BAD_REQUEST,
                        "Rating: no model is chosen, and the evaluation does not work without this task; choose one "
                                + "in Settings → AI");
    }

    @Test
    void start_noKey_answersBadRequest() {
        given(builtIn.start()).willThrow(new InvalidValueException(ModelRefusal.KEY_MISSING.with("Anthropic")));

        ProblemAssert.assertThat(mvc.post().uri("/api/evaluation/runs").exchange())
                .isProblem(HttpStatus.BAD_REQUEST, "Anthropic has no key: save one first");
    }

    @Test
    void stop_running_answersAcceptedWithRun() {
        Run run = new FakeRunRepository()
                .insert(RunFixture.builtIn()
                        .startedAt(STARTED_AT)
                        .stopRequested()
                        .build());
        given(builtIn.stop("r1")).willReturn(Optional.of(run));

        assertThat(mvc.post().uri("/api/evaluation/runs/r1/stop"))
                .hasStatus(HttpStatus.ACCEPTED)
                .bodyJson()
                .isLenientlyEqualTo("""
                        {"id": "r1", "stage": "evaluate", "status": "running", "trigger": "manual",
                         "builtIn": {"provider": "anthropic", "mode": "auto", "tier": "balanced", "small": null,
                                     "large": null, "limits": {"vacanciesPerStage": 100, "costUsd": 0.00},
                                     "usage": [], "costUsd": 0.00, "stopRequested": true, "stopReason": null}}""");
    }

    @Test
    void stop_ended_answersConflict() {
        given(builtIn.stop("r1")).willThrow(new IllegalTransitionException(BuiltInRefusal.RUN_NOT_RUNNING.with("r1")));

        ProblemAssert.assertThat(mvc.post().uri("/api/evaluation/runs/r1/stop").exchange())
                .isProblem(HttpStatus.CONFLICT, "Run r1 of the evaluation by the model is not running");
    }

    @Test
    void stop_unknown_answersNotFound() {
        given(builtIn.stop("r9")).willReturn(Optional.empty());

        ProblemAssert.assertThat(mvc.post().uri("/api/evaluation/runs/r9/stop").exchange())
                .isProblem(HttpStatus.NOT_FOUND, "No run r9");
    }
}
