package io.github.akolpako.jobscrawler.domain.assertion;

import io.github.akolpako.jobscrawler.domain.fixture.ModelRefFixture;
import io.github.akolpako.jobscrawler.domain.model.AiTask;
import io.github.akolpako.jobscrawler.domain.model.ModelTier;
import io.github.akolpako.jobscrawler.domain.model.ProviderKind;
import io.github.akolpako.jobscrawler.domain.model.TaskProblem;
import io.github.akolpako.jobscrawler.domain.model.TokenUsage;
import io.github.akolpako.jobscrawler.domain.run.BuiltInCounters;
import io.github.akolpako.jobscrawler.domain.run.BuiltInEvaluation;
import io.github.akolpako.jobscrawler.domain.run.CardCheckCounters;
import io.github.akolpako.jobscrawler.domain.run.CardCheckOutcome;
import io.github.akolpako.jobscrawler.domain.run.CardCheckRun;
import io.github.akolpako.jobscrawler.domain.run.CvAdviceRun;
import io.github.akolpako.jobscrawler.domain.run.FailedTask;
import io.github.akolpako.jobscrawler.domain.run.ModelUsage;
import io.github.akolpako.jobscrawler.domain.run.NextAttempt;
import io.github.akolpako.jobscrawler.domain.run.NextRun;
import io.github.akolpako.jobscrawler.domain.run.RefusedVacancy;
import io.github.akolpako.jobscrawler.domain.run.Run;
import io.github.akolpako.jobscrawler.domain.run.RunCounters;
import io.github.akolpako.jobscrawler.domain.run.RunMark;
import io.github.akolpako.jobscrawler.domain.run.RunRefusal;
import io.github.akolpako.jobscrawler.domain.run.RunStage;
import io.github.akolpako.jobscrawler.domain.run.RunState;
import io.github.akolpako.jobscrawler.domain.run.RunStatus;
import io.github.akolpako.jobscrawler.domain.run.RunTask;
import io.github.akolpako.jobscrawler.domain.run.SourceRequest;
import io.github.akolpako.jobscrawler.domain.run.StopReason;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import org.assertj.core.api.AbstractObjectAssert;
import org.assertj.core.api.Assertions;
import org.assertj.core.api.InstanceOfAssertFactory;
import org.jspecify.annotations.Nullable;

public final class RunAssert extends AbstractObjectAssert<RunAssert, Run> {

    /** For {@code get(RunAssert.RUN)} on an Optional. */
    public static final InstanceOfAssertFactory<Run, RunAssert> RUN =
            new InstanceOfAssertFactory<>(Run.class, RunAssert::assertThat);

    private RunAssert(Run actual) {
        super(actual, RunAssert.class);
    }

    public static RunAssert assertThat(Run actual) {
        return new RunAssert(actual);
    }

    public RunAssert hasStage(RunStage expected) {
        isNotNull();
        Assertions.assertThat(actual.stage()).as("stage of %s", subject()).isEqualTo(expected);
        return this;
    }

    /** @param expected {@code null} for a stage that is not tied to one source */
    public RunAssert hasSource(@Nullable String expected) {
        isNotNull();
        Assertions.assertThat(actual.source()).as("source of %s", subject()).isEqualTo(expected);
        return this;
    }

    public RunAssert hasStatus(RunStatus expected) {

        isNotNull();
        Assertions.assertThat(actual.status()).as("status of %s", subject()).isEqualTo(expected);
        return this;
    }

    /** Succeeded without a single error. */
    public RunAssert isOk() {
        hasStatus(RunStatus.OK);
        return hasErrors();
    }

    /** A collect run that goes, with or without a request to stop. */
    public RunAssert isCollecting(boolean stopRequested) {
        hasStage(RunStage.COLLECT);
        hasStatus(RunStatus.RUNNING);
        Assertions.assertThat(actual.stopRequested())
                .as("request to stop %s", subject())
                .isEqualTo(stopRequested);
        return this;
    }

    public RunAssert hasMerged(int expected) {
        isNotNull();
        Assertions.assertThat(actual.counters().merged())
                .as("merged of %s", subject())
                .isEqualTo(expected);
        return this;
    }

    /** Failed, and its errors are exactly these, in this order. */
    public RunAssert hasFailedWith(String... errors) {
        hasStatus(RunStatus.FAILED);
        return hasErrors(errors);
    }

    /** Exactly these errors, in this order; none when called without arguments. */
    public RunAssert hasErrors(String... expected) {
        isNotNull();
        Assertions.assertThat(actual.errors()).as("errors of %s", subject()).containsExactly(expected);
        return this;
    }

    /** Exactly these marks; none when called without arguments. */
    public RunAssert hasMarks(RunMark... expected) {
        isNotNull();
        Assertions.assertThat(actual.marks()).as("marks of %s", subject()).containsExactlyInAnyOrder(expected);
        return this;
    }

    public RunAssert hasCounters(RunCounters expected) {
        isNotNull();
        Assertions.assertThat(actual.counters()).as("counters of %s", subject()).isEqualTo(expected);
        return this;
    }

    /** @param expected {@code null} while the run is running */
    public RunAssert hasFinishedAt(@Nullable Instant expected) {
        isNotNull();
        Assertions.assertThat(actual.finishedAt().orElse(null))
                .as("finishedAt of %s", subject())
                .isEqualTo(expected);
        return this;
    }

    /** @param expected {@code null} when the run was not blocked or the refusal was not recorded */
    public RunAssert hasRefusal(@Nullable RunRefusal expected) {
        isNotNull();
        Assertions.assertThat(actual.refusal()).as("refusal of %s", subject()).isEqualTo(expected);
        return this;
    }

    /** @param expected {@code null} when the run was not refused or no answer of it was recorded */
    public RunAssert hasRefusalStatus(@Nullable Integer expected) {
        isNotNull();
        Assertions.assertThat(actual.refusalStatus())
                .as("HTTP status of the refusal of %s", subject())
                .isEqualTo(expected);
        return this;
    }

    /** Running and waiting for {@code expected}; {@code null} when it knows no next attempt. */
    public RunAssert isWaitingFor(@Nullable NextAttempt expected) {
        isNotNull();
        Assertions.assertThat(actual.state())
                .as("state of %s", subject())
                .isEqualTo(new RunState.Running(expected, actual.stopRequested()));
        return this;
    }

    /** Skipped without a request because {@code next} held its source, with the minimum interval of that time. */
    public RunAssert wasPaused(NextRun next, int minIntervalMinutes) {
        isNotNull();
        Assertions.assertThat(actual.state())
                .as("state of %s", subject())
                .isEqualTo(new RunState.Paused(actual.finishedAt().orElseThrow(), next, minIntervalMinutes));
        return hasMarks(RunMark.SKIPPED);
    }

    /** The journal of the attempts, in the order sent; none when called without arguments. */
    public RunAssert hasJournal(SourceRequest... expected) {
        isNotNull();
        Assertions.assertThat(actual.requests()).as("journal of %s", subject()).containsExactly(expected);
        return this;
    }

    /** @param expected {@code null} when the run was not blocked or the site named no {@code Retry-After} */
    public RunAssert hasRetryAfter(@Nullable Instant expected) {
        isNotNull();
        Assertions.assertThat(actual.retryAfter())
                .as("retryAfter of %s", subject())
                .isEqualTo(expected);
        return this;
    }

    /** @param expected {@code null} when the agent named no model */
    public RunAssert hasModel(@Nullable String expected) {
        isNotNull();
        Assertions.assertThat(actual.model()).as("model of %s", subject()).isEqualTo(expected);
        return this;
    }

    /** @param expected {@code null} when the agent opened this record of an evaluation stage */
    public RunAssert hasBuiltInRunId(@Nullable String expected) {
        isNotNull();
        Assertions.assertThat(actual.builtInRunId())
                .as("built-in run of %s", subject())
                .isEqualTo(expected);
        return this;
    }

    /** A collect run whose card check reads exactly {@code expected}. */
    public RunAssert hasCardCheck(CardCheckRun expected) {
        isNotNull();
        Assertions.assertThat(actual.cardCheck())
                .as("card check of %s", subject())
                .contains(expected);
        return this;
    }

    public RunAssert hasNoCardCheck() {
        isNotNull();
        Assertions.assertThat(actual.cardCheck())
                .as("card check of %s", subject())
                .isEmpty();
        return this;
    }

    /** A collect run whose card check ended for {@code expected}. */
    public RunAssert hasCardCheckEnded(CardCheckOutcome expected) {
        Assertions.assertThat(cardCheck().outcome())
                .as("outcome of the card check of %s", subject())
                .isEqualTo(expected);
        return this;
    }

    public RunAssert hasCardCounters(CardCheckCounters expected) {
        Assertions.assertThat(cardCheck().counters())
                .as("card counters of %s", subject())
                .isEqualTo(expected);
        return this;
    }

    /** @param expected {@code null} when the card check chose no model */
    public RunAssert hasCardModel(@Nullable String expected) {
        Assertions.assertThat(cardCheck().model())
                .as("card model of %s", subject())
                .isEqualTo(expected == null ? null : ModelRefFixture.anthropic(expected));
        return this;
    }

    /** The card check used only {@code model}, with these tokens in all and costing {@code costUsd}. */
    public RunAssert hasCardUsage(String model, TokenUsage tokens, String costUsd) {
        Assertions.assertThat(cardCheck().usage())
                .as("card usage of %s", subject())
                .singleElement()
                .satisfies(
                        usage -> Assertions.assertThat(usage.model()).isEqualTo(ModelRefFixture.anthropic(model)),
                        usage -> Assertions.assertThat(usage.tokens()).isEqualTo(tokens),
                        usage -> Assertions.assertThat(usage.costUsd()).isEqualByComparingTo(costUsd));
        return this;
    }

    public RunAssert hasNoCardUsage() {
        Assertions.assertThat(cardCheck().usage())
                .as("card usage of %s", subject())
                .isEmpty();
        return this;
    }

    private CardCheckRun cardCheck() {
        isNotNull();
        return actual.cardCheck().orElseThrow(() -> new AssertionError("expected a card check in " + subject()));
    }

    /** @param expected {@code null} when a price is unknown or the run called no model */
    public RunAssert hasModelCost(@Nullable String expected) {
        isNotNull();
        Assertions.assertThat(actual.modelCostUsd())
                .as("cost of the calls of %s", subject())
                .isEqualTo(expected == null ? null : new BigDecimal(expected));
        return this;
    }

    /** A run of the built-in evaluation that ended for {@code expected}. */
    public RunAssert hasStopReason(StopReason expected) {
        Assertions.assertThat(builtIn().progress())
                .as("progress of %s", subject())
                .isInstanceOfSatisfying(
                        BuiltInEvaluation.Progress.Ended.class,
                        ended -> Assertions.assertThat(ended.reason()).isEqualTo(expected));
        return this;
    }

    /** A run of the built-in evaluation that a failure of {@code task} ended. */
    public RunAssert hasFailedTask(AiTask task, @Nullable ProviderKind provider, @Nullable String model) {
        Assertions.assertThat(builtIn().findFailedTask())
                .as("failed task of %s", subject())
                .contains(new FailedTask(task, provider, model));
        return this;
    }

    /** A run of the built-in evaluation that no task stopped. */
    public RunAssert hasNoFailedTask() {
        Assertions.assertThat(builtIn().findFailedTask())
                .as("failed task of %s", subject())
                .isEmpty();
        return this;
    }

    /** A call for CV advice that ended for {@code expected}. */
    public RunAssert hasCvAdviceEnded(StopReason expected) {
        isNotNull();
        Assertions.assertThat(actual.cvAdvice())
                .as("CV advice of %s", subject())
                .get()
                .extracting(CvAdviceRun::stopReason)
                .isEqualTo(expected);
        return this;
    }

    /** A call for CV advice that chose {@code expected}. */
    public RunAssert hasCvAdviceModel(String expected) {
        isNotNull();
        Assertions.assertThat(actual.cvAdvice())
                .as("CV advice of %s", subject())
                .get()
                .extracting(CvAdviceRun::model)
                .isEqualTo(expected);
        return this;
    }

    /** A call for CV advice that recorded {@code expected} as the tier of the AI settings. */
    public RunAssert hasCvAdviceTier(ModelTier expected) {
        isNotNull();
        Assertions.assertThat(actual.cvAdvice())
                .as("CV advice of %s", subject())
                .get()
                .extracting(CvAdviceRun::tier)
                .isEqualTo(expected);
        return this;
    }

    /** A run of the built-in evaluation that goes, with or without a request to stop. */
    public RunAssert isGoing(boolean stopRequested) {
        hasStatus(RunStatus.RUNNING);
        Assertions.assertThat(builtIn().progress())
                .as("progress of %s", subject())
                .isEqualTo(new BuiltInEvaluation.Progress.Running(stopRequested));
        return this;
    }

    /** A run of the built-in evaluation whose tasks work with exactly this; none before it chose its models. */
    public RunAssert hasTasks(List<RunTask> expected) {
        Assertions.assertThat(builtIn().tasks()).as("tasks of %s", subject()).isEqualTo(expected);
        return this;
    }

    /** A run of the built-in evaluation that goes on without {@code task}. */
    public RunAssert hasBlockedTask(AiTask task, TaskProblem problem) {
        Assertions.assertThat(builtIn().tasks())
                .as("tasks of %s", subject())
                .contains(new RunTask.Blocked(task, problem));
        return this;
    }

    /** A run of the built-in evaluation started with this tier for all its tasks. */
    public RunAssert hasTier(ModelTier expected) {
        Assertions.assertThat(builtIn().tier()).as("tier of %s", subject()).isEqualTo(expected);
        return this;
    }

    /** A run of the built-in evaluation started with settings that no single tier describes. */
    public RunAssert hasNoTier() {
        Assertions.assertThat(builtIn().tier()).as("tier of %s", subject()).isNull();
        return this;
    }

    /** A run of the built-in evaluation that used exactly this, by model in the order of first use. */
    public RunAssert hasUsage(ModelUsage... expected) {
        Assertions.assertThat(builtIn().usage()).as("usage of %s", subject()).containsExactly(expected);
        return this;
    }

    /** A run of the built-in evaluation that gave up on exactly these vacancies, in this order. */
    public RunAssert hasRefused(RefusedVacancy... expected) {
        Assertions.assertThat(builtIn().refused())
                .as("refused of %s", subject())
                .containsExactly(expected);
        return this;
    }

    /** A run of the built-in evaluation whose steps stored this. */
    public RunAssert hasStepCounters(BuiltInCounters expected) {
        Assertions.assertThat(builtIn().counters())
                .as("step counters of %s", subject())
                .isEqualTo(expected);
        return this;
    }

    private BuiltInEvaluation builtIn() {
        isNotNull();
        Assertions.assertThat(actual.builtIn())
                .as("built-in evaluation of %s", subject())
                .isPresent();
        return actual.builtIn().orElseThrow();
    }

    /** Every field equal, the id and the version included; a state or an evaluation of another type differs. */
    public RunAssert hasSameStateAs(Run expected) {
        isNotNull();
        Assertions.assertThat(actual)
                .as(subject())
                .usingRecursiveComparison()
                .withStrictTypeChecking()
                .isEqualTo(expected);
        return this;
    }

    /** Every field equal except the version, which a save bumps. */
    public RunAssert hasSameStateExceptVersionAs(Run expected) {
        isNotNull();
        Assertions.assertThat(actual)
                .as(subject())
                .usingRecursiveComparison()
                .ignoringFields("version")
                .isEqualTo(expected);
        return this;
    }

    private String subject() {
        String self = "run " + actual.id() + " (" + actual.stage() + " " + actual.source() + ")";
        return descriptionText().isEmpty() ? self : self + " (" + descriptionText() + ")";
    }
}
