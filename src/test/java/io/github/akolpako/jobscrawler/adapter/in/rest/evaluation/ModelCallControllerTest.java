package io.github.akolpako.jobscrawler.adapter.in.rest.evaluation;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.BDDMockito.given;

import io.github.akolpako.jobscrawler.adapter.in.rest.shared.ProblemAssert;
import io.github.akolpako.jobscrawler.adapter.in.rest.shared.RestSliceTest;
import io.github.akolpako.jobscrawler.application.port.in.evaluation.EvaluationStage;
import io.github.akolpako.jobscrawler.application.port.in.evaluation.QueryModelCallsUseCase;
import io.github.akolpako.jobscrawler.application.port.in.evaluation.Retries;
import io.github.akolpako.jobscrawler.application.port.in.evaluation.RunModelCalls;
import io.github.akolpako.jobscrawler.application.port.out.evaluation.CallCause;
import io.github.akolpako.jobscrawler.application.port.out.evaluation.CallError;
import io.github.akolpako.jobscrawler.application.port.out.evaluation.CallErrorKind;
import io.github.akolpako.jobscrawler.application.port.out.evaluation.CallOutcome;
import io.github.akolpako.jobscrawler.application.port.out.evaluation.InvalidPart;
import io.github.akolpako.jobscrawler.application.port.out.evaluation.ModelCorrection;
import io.github.akolpako.jobscrawler.application.port.out.evaluation.PlacesOutcome;
import io.github.akolpako.jobscrawler.application.port.out.evaluation.RecordedCall;
import io.github.akolpako.jobscrawler.application.port.out.model.ProviderFailure;
import io.github.akolpako.jobscrawler.domain.fixture.ModelCallFixture;
import io.github.akolpako.jobscrawler.domain.model.TokenUsage;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.test.web.servlet.assertj.MockMvcTester;

@RestSliceTest
class ModelCallControllerTest {

    private static final TokenUsage USAGE = new TokenUsage(100, 10, 5, 50, 0);

    @Autowired
    private MockMvcTester mvc;

    @Autowired
    private QueryModelCallsUseCase calls;

    @Test
    void list_recordedCalls_answersWithCallsAndRetries() {
        RecordedCall corrected = new RecordedCall(
                "c2",
                ModelCallFixture.create()
                        .withAttempt(2, CallCause.CORRECTION)
                        .withUsage(USAGE, "0.01")
                        .withCorrection(new ModelCorrection("", "Vacancy vacancy-1: no verdict", "Only vacancy-1"))
                        .withOutcome(new CallOutcome(
                                List.of("vacancy-1", "vacancy-2"),
                                1,
                                List.of(),
                                List.of(new CallError(
                                        "vacancy-1", CallErrorKind.PART_SHAPE, "Vacancy vacancy-1: no verdict")),
                                List.of("vacancy-2"),
                                List.of("vacancy-9"),
                                new PlacesOutcome(2, 1, List.of(new InvalidPart("zurich", "no town")))))
                        .build(),
                Instant.parse("2026-12-14T08:00:00Z"));
        RecordedCall failed = new RecordedCall(
                "c3",
                ModelCallFixture.create()
                        .withBatchId("batch-2")
                        .failed(ProviderFailure.KEY_REJECTED)
                        .build(),
                null);
        given(calls.ofRun("r1"))
                .willReturn(Optional.of(new RunModelCalls(
                        List.of(corrected, failed),
                        List.of(new Retries(
                                EvaluationStage.FILTER, CallErrorKind.PART_SHAPE, 1, USAGE, new BigDecimal("0.01"))))));

        assertThat(mvc.get().uri("/api/runs/r1/model-calls"))
                .hasStatusOk()
                .bodyJson()
                .isStrictlyEqualTo("""
                        {"calls": [
                           {"id": "c2", "stage": "filter", "batchId": "batch-1", "attempt": 2, "cause": "correction",
                             "at": "2026-11-14T08:00:00Z", "durationMs": 3000, "provider": "anthropic",
                             "model": "claude-haiku-5-5",
                             "tokens": {"input": 100, "output": 10, "cacheWrite": 5, "cacheRead": 50},
                             "costUsd": 0.01, "stopReason": "end_turn", "failure": null,
                             "asked": ["vacancy-1", "vacancy-2"], "returned": 1, "accepted": [],
                             "errors": [{"vacancyId": "vacancy-1", "kind": "part_shape",
                                         "problem": "Vacancy vacancy-1: no verdict"}],
                             "missing": ["vacancy-2"], "foreign": ["vacancy-9"],
                             "places": {"asked": 2, "answered": 1,
                                        "wrong": [{"key": "zurich", "problem": "no town"}]},
                             "correction": {"problem": "Vacancy vacancy-1: no verdict", "only": "Only vacancy-1"},
                             "answerUntil": "2026-12-14T08:00:00Z"},
                           {"id": "c3", "stage": "filter", "batchId": "batch-2", "attempt": 1, "cause": "first",
                             "at": "2026-11-14T08:00:00Z", "durationMs": 3000, "provider": "anthropic",
                             "model": "claude-haiku-5-5",
                             "tokens": {"input": 0, "output": 0, "cacheWrite": 0, "cacheRead": 0},
                             "costUsd": null, "stopReason": null, "failure": "key_rejected",
                             "asked": ["vacancy-1"], "returned": 0, "accepted": [], "errors": [],
                             "missing": [], "foreign": [],
                             "places": {"asked": 0, "answered": 0, "wrong": []},
                             "correction": null, "answerUntil": null}],
                         "retries": [
                           {"stage": "filter", "reason": "part_shape", "calls": 1,
                             "tokens": {"input": 100, "output": 10, "cacheWrite": 5, "cacheRead": 50},
                             "costUsd": 0.01}]}""");
    }

    @Test
    void list_runWithoutJournal_answersEmptyLists() {
        given(calls.ofRun("r1")).willReturn(Optional.of(new RunModelCalls(List.of(), List.of())));

        assertThat(mvc.get().uri("/api/runs/r1/model-calls"))
                .hasStatusOk()
                .bodyJson()
                .isStrictlyEqualTo("""
                        {"calls": [], "retries": []}""");
    }

    @Test
    void list_unknownRun_answersNotFound() {
        given(calls.ofRun("r9")).willReturn(Optional.empty());

        ProblemAssert.assertThat(mvc.get().uri("/api/runs/r9/model-calls").exchange())
                .isProblem(HttpStatus.NOT_FOUND, "No run r9");
    }

    @Test
    void answer_kept_answersIt() {
        given(calls.answer("r1", "c2")).willReturn(Optional.of("{\"verdicts\": []}"));

        assertThat(mvc.get().uri("/api/runs/r1/model-calls/c2/answer"))
                .hasStatusOk()
                .bodyJson()
                .isStrictlyEqualTo("""
                        {"answer": "{\\"verdicts\\": []}"}""");
    }

    @Test
    void answer_gone_answersNotFound() {
        given(calls.answer("r1", "c2")).willReturn(Optional.empty());

        ProblemAssert.assertThat(
                        mvc.get().uri("/api/runs/r1/model-calls/c2/answer").exchange())
                .isProblem(HttpStatus.NOT_FOUND, "The answer of this model call is not kept (any more)");
    }
}
