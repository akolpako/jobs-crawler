package io.github.akolpako.jobscrawler.domain.run;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import io.github.akolpako.jobscrawler.domain.assertion.RunAssert;
import io.github.akolpako.jobscrawler.domain.fixture.NextAttemptFixture;
import io.github.akolpako.jobscrawler.domain.fixture.RunFixture;
import io.github.akolpako.jobscrawler.domain.fixture.SourceRequestFixture;
import io.github.akolpako.jobscrawler.domain.model.TokenUsage;
import io.github.akolpako.jobscrawler.domain.shared.IllegalTransitionException;
import io.github.akolpako.jobscrawler.domain.shared.InvalidValueException;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Set;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.MethodSource;

class RunTest {

    private static final Instant STARTED_AT = Instant.parse("2026-11-14T08:00:00Z");
    private static final Instant FINISHED_AT = Instant.parse("2026-11-14T08:10:00Z");
    private static final String HAIKU = "claude-haiku-5-5";

    @Test
    void start_stage_isRunningWithZeroCounters() {
        Run run = Run.start(RunStage.COLLECT, "jobsch", false, STARTED_AT);

        RunAssert.assertThat(run)
                .hasStatus(RunStatus.RUNNING)
                .hasCounters(RunCounters.ZERO)
                .hasFinishedAt(null);
    }

    private static RunSnapshot snapshot(Run run, RunStage stage, RunState state, BuiltInEvaluation builtIn) {
        return snapshot(run, stage, state, null, builtIn);
    }

    private static RunSnapshot snapshot(
            Run run, RunStage stage, RunState state, String builtInRunId, BuiltInEvaluation builtIn) {
        return new RunSnapshot(
                "r1",
                stage,
                null,
                false,
                null,
                RunTrigger.MANUAL,
                state,
                RunCounters.ZERO,
                Set.of(),
                List.of(),
                run.startedAt(),
                null,
                null,
                null,
                null,
                builtInRunId,
                builtIn,
                null,
                1L,
                List.of());
    }

    @ParameterizedTest
    @EnumSource(
            value = RunStage.class,
            names = {"FILTER", "RATING"})
    void startStage_byBuiltInRun_isRunningAndNamesIt(RunStage stage) {
        Run run = Run.startStage(stage, "evaluate-1", STARTED_AT);

        RunAssert.assertThat(run).hasStage(stage).hasStatus(RunStatus.RUNNING).hasBuiltInRunId("evaluate-1");
    }

    @Test
    void startStage_byAgent_namesNoBuiltInRun() {
        Run run = Run.startStage(RunStage.FILTER, null, STARTED_AT);

        RunAssert.assertThat(run).hasBuiltInRunId(null);
    }

    @Test
    void startStage_builtInRunOfCollect_throws() {
        assertThatThrownBy(() -> Run.startStage(RunStage.COLLECT, "evaluate-1", STARTED_AT))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void restore_builtInRunOfCollect_throws() {
        Run run = Run.start(RunStage.COLLECT, "jobsch", false, STARTED_AT);

        assertThatThrownBy(() -> Run.restore(snapshot(run, RunStage.COLLECT, RunState.RUNNING, "evaluate-1", null)))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void end_doneAfterStopRequested_endsStopped() {
        Run run = RunFixture.builtIn().build();
        run.requestStop();

        run.end(StopReason.DONE, null, FINISHED_AT);

        RunAssert.assertThat(run).isOk().hasMarks(RunMark.STOPPED).hasStopReason(StopReason.STOPPED);
    }

    @Test
    void end_limitAfterStopRequested_keepsLimit() {
        Run run = RunFixture.builtIn().build();
        run.requestStop();

        run.end(StopReason.LIMIT_VACANCIES, null, FINISHED_AT);

        RunAssert.assertThat(run).hasStopReason(StopReason.LIMIT_VACANCIES);
    }

    @Test
    void restore_evaluateWithoutBuiltIn_throws() {
        Run run = RunFixture.builtIn().build();

        assertThatThrownBy(() -> Run.restore(snapshot(run, RunStage.EVALUATE, RunState.RUNNING, null)))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void restore_filterWithBuiltIn_throws() {
        Run run = RunFixture.builtIn().build();
        BuiltInEvaluation builtIn = run.builtIn().orElseThrow();

        assertThatThrownBy(() -> Run.restore(snapshot(run, RunStage.FILTER, RunState.RUNNING, builtIn)))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void restore_endedBuiltInOfRunningRun_throws() {
        Run run =
                RunFixture.builtIn().endedAt(FINISHED_AT, StopReason.DONE, null).build();
        BuiltInEvaluation builtIn = run.builtIn().orElseThrow();

        assertThatThrownBy(() -> Run.restore(snapshot(run, RunStage.EVALUATE, RunState.RUNNING, builtIn)))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void restore_goingBuiltInOfFinishedRun_throws() {
        Run run = RunFixture.builtIn().build();
        BuiltInEvaluation builtIn = run.builtIn().orElseThrow();
        RunState finished = new RunState.Finished(RunStatus.OK, FINISHED_AT);

        assertThatThrownBy(() -> Run.restore(snapshot(run, RunStage.EVALUATE, finished, builtIn)))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void end_limitByMoney_endsOkMarkedLimit() {
        Run run = RunFixture.builtIn().build();

        run.end(StopReason.LIMIT_COST, null, FINISHED_AT);

        RunAssert.assertThat(run).isOk().hasMarks(RunMark.LIMIT).hasStopReason(StopReason.LIMIT_COST);
    }

    @Test
    void end_keyRejected_failsWithError() {
        Run run = RunFixture.builtIn().build();

        run.end(StopReason.KEY_REJECTED, "401 authentication_error", FINISHED_AT);

        RunAssert.assertThat(run).hasFailedWith("401 authentication_error").hasStopReason(StopReason.KEY_REJECTED);
    }

    @Test
    void succeed_builtIn_throws() {
        Run run = RunFixture.builtIn().build();

        assertThatThrownBy(() -> run.succeed(FINISHED_AT)).isInstanceOf(IllegalStateException.class);
    }

    @Test
    void chooseModels_chosenAlready_throws() {
        Run run = RunFixture.builtIn().withModelsChosen().build();
        ChosenModels other = new ChosenModels(HAIKU, HAIKU, null, "claude-sonnet-5-5");

        assertThatThrownBy(() -> run.chooseModels(other)).isInstanceOf(IllegalStateException.class);
    }

    @Test
    void used_sameModelTwice_addsUp() {
        Run run = RunFixture.builtIn().withUsage(HAIKU, "0.10").build();

        run.used(HAIKU, new TokenUsage(500, 50, 10, 20, 1), new BigDecimal("0.05"));

        RunAssert.assertThat(run)
                .hasUsage(new ModelUsage(HAIKU, new TokenUsage(1500, 150, 10, 20, 1), new BigDecimal("0.15")));
    }

    @Test
    void costUsd_modelWithoutPrice_isUnknown() {
        Run run = RunFixture.builtIn()
                .withUsage(HAIKU, "0.10")
                .withUsage("claude-x", null)
                .build();

        assertThat(run.builtIn().orElseThrow().costUsd()).isNull();
    }

    @Test
    void requestStop_endedRun_throws() {
        Run run =
                RunFixture.builtIn().endedAt(FINISHED_AT, StopReason.DONE, null).build();

        assertThatThrownBy(run::requestStop).isInstanceOf(IllegalTransitionException.class);
    }

    @Test
    void takenBy_secondModel_keepsFirst() {
        Run run = RunFixture.evaluation(RunStage.FILTER).withModel(HAIKU).build();

        run.takenBy("claude-sonnet-5-5");

        RunAssert.assertThat(run).hasModel(HAIKU);
    }

    @Test
    void takenBy_paddedModel_storesItStripped() {
        Run run = RunFixture.evaluation(RunStage.FILTER).build();

        run.takenBy(" " + HAIKU + " ");

        RunAssert.assertThat(run).hasModel(HAIKU);
    }

    @ParameterizedTest
    @MethodSource("badModels")
    void checkModel_blankOrTooLong_throws(String model) {
        assertThatThrownBy(() -> Run.checkModel(model)).isInstanceOf(InvalidValueException.class);
    }

    @Test
    void takenBy_finishedRun_throws() {
        Run run = RunFixture.evaluation(RunStage.FILTER).succeeded().build();

        assertThatThrownBy(() -> run.takenBy(HAIKU)).isInstanceOf(IllegalTransitionException.class);
    }

    private static Stream<String> badModels() {
        return Stream.of(" ", "m".repeat(Run.MAX_MODEL + 1));
    }

    @Test
    void succeed_running_isOkWithFinishTime() {
        Run run = RunFixture.collect().startedAt(STARTED_AT).build();

        run.succeed(FINISHED_AT);

        RunAssert.assertThat(run).hasStatus(RunStatus.OK).hasFinishedAt(FINISHED_AT);
    }

    @Test
    void fail_running_isFailedWithError() {
        Run run = RunFixture.collect().startedAt(STARTED_AT).build();

        run.fail("interrupted by restart", FINISHED_AT);

        RunAssert.assertThat(run).hasFailedWith("interrupted by restart");
    }

    @Test
    void succeed_alreadyFinished_throws() {
        Run run = RunFixture.collect().startedAt(STARTED_AT).build();
        run.succeed(FINISHED_AT);

        assertThatThrownBy(() -> run.succeed(FINISHED_AT)).isInstanceOf(IllegalTransitionException.class);
    }

    @Test
    void mark_sameMarkTwice_keepsOne() {
        Run run = RunFixture.collect().startedAt(STARTED_AT).build();
        run.mark(RunMark.LIMIT);

        run.mark(RunMark.LIMIT);

        RunAssert.assertThat(run).hasMarks(RunMark.LIMIT);
    }

    @Test
    void blocked_running_isMarkedWithRetryAfter() {
        Run run = RunFixture.collect().startedAt(STARTED_AT).build();

        run.blocked(FINISHED_AT.plusSeconds(3600));

        RunAssert.assertThat(run).hasMarks(RunMark.BLOCKED).hasRetryAfter(FINISHED_AT.plusSeconds(3600));
    }

    @Test
    void blocked_withRefusal_keepsRefusal() {
        Run run = RunFixture.collect().startedAt(STARTED_AT).build();

        run.blocked(null, new RunRefusal(1, 0, List.of("Retry-After"), null));

        RunAssert.assertThat(run)
                .hasMarks(RunMark.BLOCKED)
                .hasRetryAfter(null)
                .hasRefusal(new RunRefusal(1, 0, List.of("Retry-After"), null));
    }

    @ParameterizedTest
    @CsvSource({"0, 5, 1", "1, -1, 1", "1, 5, 0"})
    void refusal_outOfRange_throws(int request, long seconds, int searchPage) {
        List<String> headers = List.of();

        assertThatThrownBy(() -> new RunRefusal(request, seconds, headers, searchPage))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void count_finished_throws() {
        Run run = RunFixture.collect().startedAt(STARTED_AT).build();
        run.succeed(FINISHED_AT);

        assertThatThrownBy(() -> run.count(new RunCounters(1, 1, 0, 1, 0, 2, 0, 0, 0, 0)))
                .isInstanceOf(IllegalTransitionException.class);
    }

    @Test
    void planNext_running_waitsForIt() {
        NextAttempt next = NextAttemptFixture.create().build();
        Run run = RunFixture.collect().build();

        run.planNext(next);

        RunAssert.assertThat(run).isWaitingFor(next);
    }

    @Test
    void planNext_null_waitsForNothing() {
        Run run = RunFixture.collect()
                .waitingFor(NextAttemptFixture.create().build())
                .build();

        run.planNext(null);

        RunAssert.assertThat(run).isWaitingFor(null);
    }

    @Test
    void planNext_finished_throws() {
        Run run = RunFixture.collect().succeeded().build();
        NextAttempt next = NextAttemptFixture.create().build();

        assertThatThrownBy(() -> run.planNext(next)).isInstanceOf(IllegalTransitionException.class);
    }

    @Test
    void succeed_waiting_dropsTheNextAttempt() {
        Run run = RunFixture.collect()
                .waitingFor(NextAttemptFixture.create().build())
                .build();

        run.succeed(FINISHED_AT);

        assertThat(run.state()).isEqualTo(new RunState.Finished(RunStatus.OK, FINISHED_AT));
    }

    @Test
    void refusalStatus_refusedByTheLastRequest_isItsStatus() {
        Run run = RunFixture.collect()
                .withJournal(
                        SourceRequestFixture.create().withFound(10).build(),
                        SourceRequestFixture.create()
                                .withN(2)
                                .answered(999, RequestOutcome.BLOCKED)
                                .build())
                .blockedBy(new RunRefusal(2, 9, List.of(), 2))
                .build();

        RunAssert.assertThat(run).hasRefusalStatus(999);
    }

    @Test
    void refusalStatus_noRequestsRecorded_isUnknown() {
        Run run = RunFixture.collect()
                .blockedBy(new RunRefusal(2, 9, List.of(), 2))
                .build();

        RunAssert.assertThat(run).hasRefusalStatus(null);
    }

    @Test
    void refusalStatus_throttledRunThatGoesOn_isUnknown() {
        Run run = RunFixture.collect()
                .withJournal(SourceRequestFixture.create().build())
                .build();

        RunAssert.assertThat(run).hasRefusalStatus(null);
    }
}
