package io.github.akolpako.jobscrawler.application.evaluation.calls;

import static org.assertj.core.api.Assertions.assertThat;

import io.github.akolpako.jobscrawler.application.fake.FakeModelCallJournal;
import io.github.akolpako.jobscrawler.application.fake.FakeRunRepository;
import io.github.akolpako.jobscrawler.application.port.in.evaluation.EvaluationStage;
import io.github.akolpako.jobscrawler.application.port.in.evaluation.Retries;
import io.github.akolpako.jobscrawler.application.port.in.evaluation.RunModelCalls;
import io.github.akolpako.jobscrawler.application.port.out.evaluation.CallCause;
import io.github.akolpako.jobscrawler.application.port.out.evaluation.CallError;
import io.github.akolpako.jobscrawler.application.port.out.evaluation.CallErrorKind;
import io.github.akolpako.jobscrawler.application.port.out.evaluation.CallOutcome;
import io.github.akolpako.jobscrawler.application.port.out.evaluation.PlacesOutcome;
import io.github.akolpako.jobscrawler.domain.fixture.ModelCallFixture;
import io.github.akolpako.jobscrawler.domain.fixture.RunFixture;
import io.github.akolpako.jobscrawler.domain.model.TokenUsage;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import org.assertj.core.api.InstanceOfAssertFactories;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class ModelCallQueryServiceTest {

    private static final Instant NOW = Instant.parse("2026-11-20T08:00:00Z");
    private static final TokenUsage SMALL = new TokenUsage(100, 10, 0, 0, 0);
    private static final CallOutcome SHAPE_AND_MISSING = new CallOutcome(
            List.of("vacancy-1", "vacancy-2"),
            1,
            List.of(),
            List.of(new CallError("vacancy-1", CallErrorKind.PART_SHAPE, "Vacancy vacancy-1: no verdict")),
            List.of("vacancy-2"),
            List.of(),
            PlacesOutcome.NONE);

    private final FakeRunRepository runs = new FakeRunRepository();
    private final FakeModelCallJournal journal = new FakeModelCallJournal();
    private final ModelCallQueryService service =
            new ModelCallQueryService(runs, journal, Clock.fixed(NOW, ZoneOffset.UTC));

    private String runId;

    @BeforeEach
    void storeRun() {
        runId = runs.insert(RunFixture.builtIn().build()).id();
    }

    private ModelCallFixture call(String batchId) {
        return ModelCallFixture.create().withRunId(runId).withBatchId(batchId);
    }

    private void correctedBatch(String batchId, EvaluationStage stage, @Nullable String costUsd) {
        journal.record(
                call(batchId).withStage(stage).withOutcome(SHAPE_AND_MISSING).build());
        journal.record(call(batchId)
                .withStage(stage)
                .withAttempt(2, CallCause.CORRECTION)
                .withUsage(SMALL, costUsd)
                .build());
    }

    private static Retries retries(
            EvaluationStage stage, CallErrorKind reason, int calls, TokenUsage tokens, @Nullable String costUsd) {
        return new Retries(stage, reason, calls, tokens, costUsd == null ? null : new BigDecimal(costUsd));
    }

    @Test
    void ofRun_correctionsAndRedFlags_sumsThemByStageAndReason() {
        correctedBatch("batch-1", EvaluationStage.FILTER, "0.01");
        correctedBatch("batch-2", EvaluationStage.FILTER, null);
        correctedBatch("batch-3", EvaluationStage.RATING, null);
        journal.record(call("batch-4")
                .withStage(EvaluationStage.RATING)
                .withAttempt(2, CallCause.RED_FLAG)
                .withUsage(SMALL, "0.02")
                .build());

        TokenUsage twice = new TokenUsage(200, 20, 0, 0, 0);
        assertThat(service.ofRun(runId))
                .get()
                .extracting(RunModelCalls::retries)
                .asInstanceOf(InstanceOfAssertFactories.list(Retries.class))
                .containsExactly(
                        retries(EvaluationStage.FILTER, CallErrorKind.PART_SHAPE, 2, twice, "0.01"),
                        retries(EvaluationStage.FILTER, CallErrorKind.MISSING, 2, twice, "0.01"),
                        retries(EvaluationStage.RATING, CallErrorKind.PART_SHAPE, 1, SMALL, null),
                        retries(EvaluationStage.RATING, CallErrorKind.MISSING, 1, SMALL, null),
                        retries(EvaluationStage.RATING, CallErrorKind.RED_FLAG, 1, SMALL, "0.02"));
    }

    @Test
    void ofRun_correctionAfterCheck_countsItForTheAnswerOfTheFilter() {
        journal.record(call("batch-1").withOutcome(SHAPE_AND_MISSING).build());
        journal.record(call("batch-1").withAttempt(2, CallCause.REJECTION_CHECK).build());
        journal.record(call("batch-1")
                .withAttempt(3, CallCause.CORRECTION)
                .withUsage(SMALL, null)
                .build());

        assertThat(service.ofRun(runId))
                .get()
                .extracting(RunModelCalls::retries)
                .asInstanceOf(InstanceOfAssertFactories.list(Retries.class))
                .containsExactly(
                        retries(EvaluationStage.FILTER, CallErrorKind.PART_SHAPE, 1, SMALL, null),
                        retries(EvaluationStage.FILTER, CallErrorKind.MISSING, 1, SMALL, null));
    }

    @Test
    void ofRun_checkRepeated_countsOnlyTheRepetition() {
        journal.record(call("batch-1").build());
        journal.record(call("batch-1")
                .withAttempt(2, CallCause.REJECTION_CHECK)
                .withOutcome(SHAPE_AND_MISSING)
                .build());
        journal.record(call("batch-1")
                .withAttempt(3, CallCause.REJECTION_CHECK)
                .withUsage(SMALL, null)
                .build());

        assertThat(service.ofRun(runId))
                .get()
                .extracting(RunModelCalls::retries)
                .asInstanceOf(InstanceOfAssertFactories.list(Retries.class))
                .containsExactly(
                        retries(EvaluationStage.FILTER, CallErrorKind.PART_SHAPE, 1, SMALL, null),
                        retries(EvaluationStage.FILTER, CallErrorKind.MISSING, 1, SMALL, null));
    }

    @Test
    void ofRun_runWithoutJournal_givesEmptyLists() {
        assertThat(service.ofRun(runId)).contains(new RunModelCalls(List.of(), List.of()));
    }

    @Test
    void ofRun_unknownRun_givesNone() {
        assertThat(service.ofRun("run-9")).isEmpty();
    }

    @Test
    void answer_kept_givesIt() {
        journal.record(call("batch-1").at(NOW).withAnswer("{}").build());

        assertThat(service.answer(runId, "call-1")).contains("{}");
    }

    @Test
    void answer_olderThanItIsKept_givesNone() {
        journal.record(call("batch-1")
                .at(Instant.parse("2026-10-01T08:00:00Z"))
                .withAnswer("{}")
                .build());

        assertThat(service.answer(runId, "call-1")).isEmpty();
    }
}
