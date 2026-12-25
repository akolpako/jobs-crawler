package io.github.akolpako.jobscrawler.domain.run;

import static io.github.akolpako.jobscrawler.domain.fixture.ModelRefFixture.anthropic;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import io.github.akolpako.jobscrawler.domain.assertion.RunAssert;
import io.github.akolpako.jobscrawler.domain.fixture.NextAttemptFixture;
import io.github.akolpako.jobscrawler.domain.fixture.RunFixture;
import io.github.akolpako.jobscrawler.domain.fixture.RunTasksFixture;
import io.github.akolpako.jobscrawler.domain.fixture.SourceRequestFixture;
import io.github.akolpako.jobscrawler.domain.model.AiTask;
import io.github.akolpako.jobscrawler.domain.model.Effort;
import io.github.akolpako.jobscrawler.domain.model.ModelRef;
import io.github.akolpako.jobscrawler.domain.model.TokenUsage;
import io.github.akolpako.jobscrawler.domain.shared.IllegalTransitionException;
import io.github.akolpako.jobscrawler.domain.shared.InvalidValueException;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Set;
import java.util.function.Consumer;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.MethodSource;

class RunTest {

    private static final Instant STARTED_AT = Instant.parse("2026-11-14T08:00:00Z");
    private static final Instant FINISHED_AT = Instant.parse("2026-11-14T08:10:00Z");
    private static final ModelRef HAIKU = anthropic("claude-haiku-5-5");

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
        return snapshot(run, stage, state, builtInRunId, builtIn, null);
    }

    private static RunSnapshot snapshot(
            Run run,
            RunStage stage,
            RunState state,
            String builtInRunId,
            BuiltInEvaluation builtIn,
            CardCheckRun cardCheck) {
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
                cardCheck,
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
    void startStage_countsNoVerdictsYet() {
        Run run = Run.startStage(RunStage.FILTER, null, STARTED_AT);

        RunAssert.assertThat(run).hasCounters(RunCounters.evaluation(0, 0, 0));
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
    void restore_filterWithCardCheck_throws() {
        Run run = RunFixture.collect().withCardCheck().build();
        CardCheckRun cardCheck = run.cardCheck().orElseThrow();

        assertThatThrownBy(() -> Run.restore(snapshot(run, RunStage.FILTER, RunState.RUNNING, null, null, cardCheck)))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void startCardCheck_collectRun_hasNoModelNoCardsAndNoOutcome() {
        Run run = RunFixture.collect().build();

        run.startCardCheck();

        RunAssert.assertThat(run)
                .hasCardCheck(new CardCheckRun(null, null, List.of(), CardCheckCounters.ZERO, null))
                .hasModelCost("0.00");
    }

    @ParameterizedTest
    @MethodSource("runsOfOtherStages")
    void startCardCheck_runOfAnotherStage_throws(Run run) {
        assertThatThrownBy(run::startCardCheck).isInstanceOf(IllegalStateException.class);
    }

    private static Stream<Run> runsOfOtherStages() {
        return Stream.of(
                RunFixture.evaluation(RunStage.FILTER).build(),
                RunFixture.evaluation(RunStage.RATING).build(),
                RunFixture.builtIn().build(),
                RunFixture.cvReview().build());
    }

    @Test
    void startCardCheck_secondOne_throws() {
        Run run = RunFixture.collect().withCardCheck().build();

        assertThatThrownBy(run::startCardCheck).isInstanceOf(IllegalStateException.class);
    }

    @Test
    void used_collectRunWithoutCardCheck_throws() {
        Run run = RunFixture.collect().build();

        assertThatThrownBy(() -> run.used(HAIKU, TokenUsage.NONE, BigDecimal.ONE))
                .isInstanceOf(IllegalStateException.class);
    }

    @Test
    void used_twoCallsOfOneModel_sumsThem() {
        Run run = RunFixture.collect().withCardModel(HAIKU.model()).build();

        run.used(HAIKU, new TokenUsage(1000, 100, 20, 30, 1), new BigDecimal("0.01"));
        run.used(HAIKU, new TokenUsage(500, 50, 5, 5, 0), new BigDecimal("0.02"));

        RunAssert.assertThat(run)
                .hasCardCheck(new CardCheckRun(
                        HAIKU,
                        Effort.MEDIUM,
                        List.of(new ModelUsage(HAIKU, new TokenUsage(1500, 150, 25, 35, 1), new BigDecimal("0.03"))),
                        CardCheckCounters.ZERO,
                        null))
                .hasModelCost("0.03");
    }

    @Test
    void used_modelOfUnknownPrice_leavesTheCostUnknown() {
        Run run = RunFixture.collect()
                .withCardCheck()
                .withUsage(HAIKU.model(), "0.01")
                .build();

        run.used(anthropic("claude-x"), TokenUsage.NONE, null);

        RunAssert.assertThat(run).hasModelCost(null);
    }

    @Test
    void cardChecked_twice_sumsTheCounters() {
        Run run = RunFixture.collect().withCardCounters(10, 4, 2, 1).build();

        run.cardChecked(new CardCheckCounters(5, 1, 1, 2));

        RunAssert.assertThat(run)
                .hasCardCheck(new CardCheckRun(null, null, List.of(), new CardCheckCounters(15, 5, 3, 3), null));
    }

    @Test
    void chooseCardModel_secondOne_throws() {
        Run run = RunFixture.collect().withCardModel(HAIKU.model()).build();

        assertThatThrownBy(() -> run.chooseCardModel(HAIKU, Effort.LOW)).isInstanceOf(IllegalStateException.class);
    }

    @Test
    void endCardCheck_goingCheck_recordsTheOutcomeAndTheRunGoesOn() {
        Run run = RunFixture.collect().withCardCheck().build();

        run.endCardCheck(CardCheckOutcome.NO_KEY);

        RunAssert.assertThat(run)
                .hasStatus(RunStatus.RUNNING)
                .hasCardCheck(new CardCheckRun(null, null, List.of(), CardCheckCounters.ZERO, CardCheckOutcome.NO_KEY));
    }

    @ParameterizedTest
    @MethodSource("changesOfACardCheck")
    void cardCheck_changedAfterItsEnd_throws(Consumer<Run> change) {
        Run run = RunFixture.collect().withCardOutcome(CardCheckOutcome.DONE).build();

        assertThatThrownBy(() -> change.accept(run)).isInstanceOf(IllegalStateException.class);
    }

    private static Stream<Consumer<Run>> changesOfACardCheck() {
        return Stream.of(
                run -> run.chooseCardModel(HAIKU, Effort.LOW),
                run -> run.used(HAIKU, TokenUsage.NONE, BigDecimal.ONE),
                run -> run.cardChecked(CardCheckCounters.ZERO),
                run -> run.endCardCheck(CardCheckOutcome.DONE));
    }

    @ParameterizedTest
    @CsvSource({"-1,0,0,0", "0,-1,0,0", "0,0,-1,0", "0,0,0,-1", "3,2,2,0"})
    void cardCheckCounters_notAddingUp_throws(int judged, int rejected, int deferred, int unanswered) {
        assertThatThrownBy(() -> new CardCheckCounters(judged, rejected, deferred, unanswered))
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
        List<RunTask> other =
                RunTasksFixture.create().with(AiTask.RATING, "claude-haiku-5-5").build();

        assertThatThrownBy(() -> run.chooseModels(other)).isInstanceOf(IllegalStateException.class);
    }

    @Test
    void used_sameModelTwice_addsUp() {
        Run run = RunFixture.builtIn().withUsage(HAIKU.model(), "0.10").build();

        run.used(HAIKU, new TokenUsage(500, 50, 10, 20, 1), new BigDecimal("0.05"));

        RunAssert.assertThat(run)
                .hasUsage(new ModelUsage(HAIKU, new TokenUsage(1500, 150, 10, 20, 1), new BigDecimal("0.15")));
    }

    @Test
    void costUsd_modelWithoutPrice_isUnknown() {
        Run run = RunFixture.builtIn()
                .withUsage(HAIKU.model(), "0.10")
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
    void requestStop_collectRun_keepsGoingUntilItEnds() {
        Run run = RunFixture.collect().build();

        run.requestStop();

        RunAssert.assertThat(run).isCollecting(true).hasMarks();
    }

    @Test
    void requestStop_endedCollectRun_throws() {
        Run run = RunFixture.collect().succeeded().build();

        assertThatThrownBy(run::requestStop).isInstanceOf(IllegalTransitionException.class);
    }

    @Test
    void planNext_stopRequested_keepsTheRequest() {
        Run run = RunFixture.collect().stopRequested().build();

        run.planNext(NextAttemptFixture.create().build());

        RunAssert.assertThat(run).isCollecting(true);
    }

    @Test
    void succeed_stopRequested_isMarkedStopped() {
        Run run = RunFixture.collect().stopRequested().build();

        run.succeed(FINISHED_AT);

        RunAssert.assertThat(run).isOk().hasMarks(RunMark.STOPPED);
        assertThat(run.stopRequested()).isFalse();
    }

    @Test
    void fail_stopRequested_isNotMarkedStopped() {
        Run run = RunFixture.collect().stopRequested().build();

        run.fail("database went away", FINISHED_AT);

        RunAssert.assertThat(run).hasFailedWith("database went away").hasMarks();
    }

    @Test
    void takeOverStop_storedCopyNotAsked_throws() {
        Run run = RunFixture.collect().build();
        Run stored = RunFixture.collect().build();

        assertThatThrownBy(() -> run.takeOverStop(stored)).isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void takenBy_secondModel_keepsFirst() {
        Run run =
                RunFixture.evaluation(RunStage.FILTER).withModel(HAIKU.model()).build();

        run.takenBy("claude-sonnet-5-5");

        RunAssert.assertThat(run).hasModel(HAIKU.model());
    }

    @Test
    void takenBy_paddedModel_storesItStripped() {
        Run run = RunFixture.evaluation(RunStage.FILTER).build();

        run.takenBy(" " + HAIKU.model() + " ");

        RunAssert.assertThat(run).hasModel(HAIKU.model());
    }

    @ParameterizedTest
    @MethodSource("badModels")
    void checkModel_blankOrTooLong_throws(String model) {
        assertThatThrownBy(() -> Run.checkModel(model)).isInstanceOf(InvalidValueException.class);
    }

    @Test
    void takenBy_finishedRun_throws() {
        Run run = RunFixture.evaluation(RunStage.FILTER).succeeded().build();

        assertThatThrownBy(() -> run.takenBy(HAIKU.model())).isInstanceOf(IllegalTransitionException.class);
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

        assertThatThrownBy(() -> run.count(new RunCounters(1, 1, 0, 1, 0, 2, 0, 0, 0, 0, null)))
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
