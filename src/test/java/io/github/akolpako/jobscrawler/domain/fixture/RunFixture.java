package io.github.akolpako.jobscrawler.domain.fixture;

import io.github.akolpako.jobscrawler.domain.model.ModelLimits;
import io.github.akolpako.jobscrawler.domain.model.ModelTier;
import io.github.akolpako.jobscrawler.domain.model.ProviderKind;
import io.github.akolpako.jobscrawler.domain.model.TokenUsage;
import io.github.akolpako.jobscrawler.domain.run.BuiltInCounters;
import io.github.akolpako.jobscrawler.domain.run.CardCheckCounters;
import io.github.akolpako.jobscrawler.domain.run.CardCheckOutcome;
import io.github.akolpako.jobscrawler.domain.run.CvAdviceRun;
import io.github.akolpako.jobscrawler.domain.run.FailedTask;
import io.github.akolpako.jobscrawler.domain.run.ModelUsage;
import io.github.akolpako.jobscrawler.domain.run.NextAttempt;
import io.github.akolpako.jobscrawler.domain.run.NextRun;
import io.github.akolpako.jobscrawler.domain.run.Run;
import io.github.akolpako.jobscrawler.domain.run.RunCounters;
import io.github.akolpako.jobscrawler.domain.run.RunMark;
import io.github.akolpako.jobscrawler.domain.run.RunRefusal;
import io.github.akolpako.jobscrawler.domain.run.RunStage;
import io.github.akolpako.jobscrawler.domain.run.RunTask;
import io.github.akolpako.jobscrawler.domain.run.RunTrigger;
import io.github.akolpako.jobscrawler.domain.run.SourceRequest;
import io.github.akolpako.jobscrawler.domain.run.StopReason;
import java.math.BigDecimal;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import org.jspecify.annotations.Nullable;

/**
 * An unsaved run built by the domain's own transitions: started, then counted and marked, then finished when asked.
 * It is still running unless {@link #succeeded}, {@link #succeededAt} or {@link #failedAt} finishes it.
 */
public final class RunFixture {

    private final RunStage stage;
    private @Nullable String source;
    private @Nullable String launchId;
    private @Nullable RunTrigger trigger;
    private boolean dryRun;
    private Instant startedAt = Instant.parse("2026-11-14T08:00:00Z");
    private List<RunMark> marks = List.of();
    private @Nullable RunCounters counters;
    private BuiltInCounters stepCounters = BuiltInCounters.ZERO;
    private @Nullable Instant finishedAt;
    private boolean finishedAMinuteLater;
    private @Nullable String error;
    private @Nullable Instant retryAfter;
    private @Nullable RunRefusal refusal;
    private @Nullable String model;
    private @Nullable String builtInRunId;
    private @Nullable ModelTier tier = ModelTier.BALANCED;
    private ModelLimits limits = ModelLimits.DEFAULT;
    private List<RunTask> tasks = List.of();
    private final List<ModelUsage> usage = new ArrayList<>();
    private boolean stopRequested;
    private @Nullable StopReason stopReason;
    private @Nullable FailedTask failed;
    private @Nullable String vacancyId;
    private String cvId = CvFixture.CV_ID;
    private List<SourceRequest> requests = List.of();
    private @Nullable NextAttempt nextAttempt;
    private List<String> survivedErrors = List.of();
    private boolean cardsChecked;
    private @Nullable String cardModel;
    private CardCheckCounters cardCounters = CardCheckCounters.ZERO;
    private @Nullable CardCheckOutcome cardOutcome;
    private @Nullable NextRun pausedBy;
    private int pausedInterval;

    private RunFixture(
            RunStage stage, @Nullable String source, @Nullable String launchId, @Nullable RunTrigger trigger) {
        this.stage = stage;
        this.source = source;
        this.launchId = launchId;
        this.trigger = trigger;
    }

    /** The collect run of source {@code jobsch} in launch {@code launch-1}, started by hand. */
    public static RunFixture collect() {
        return new RunFixture(RunStage.COLLECT, "jobsch", "launch-1", RunTrigger.MANUAL);
    }

    /** A run of an evaluation stage: no source, no launch, no trigger. */
    public static RunFixture evaluation(RunStage stage) {
        return new RunFixture(stage, null, null, null);
    }

    /**
     * A run of the built-in evaluation of Anthropic, started by hand with the tier balanced and the default limits;
     * it has chosen no models.
     */
    public static RunFixture builtIn() {
        return new RunFixture(RunStage.EVALUATE, null, null, null);
    }

    /**
     * A call for the general recommendations on the CV {@link CvFixture#CV_ID}, started by hand with the tier
     * balanced; it has chosen no model.
     */
    public static RunFixture cvReview() {
        return new RunFixture(RunStage.CV, CvAdviceRun.GENERAL, null, RunTrigger.MANUAL);
    }

    /** A call for the recommendations on the CV {@link CvFixture#CV_ID} for the vacancy, as {@link #cvReview()}. */
    public static RunFixture cvFit(String vacancyId) {
        RunFixture fixture = new RunFixture(RunStage.CV, vacancyId, null, RunTrigger.MANUAL);
        fixture.vacancyId = vacancyId;
        return fixture;
    }

    /** The upload of the CV a call for advice read. */
    public RunFixture withCvId(String cvId) {
        this.cvId = cvId;
        return this;
    }

    /** Started with settings that do not give every task the model of one tier. */
    public RunFixture withoutTier() {
        this.tier = null;
        return this;
    }

    public RunFixture withLimits(int vacanciesPerStage, String costUsd) {
        this.limits = new ModelLimits(vacanciesPerStage, new BigDecimal(costUsd));
        return this;
    }

    /** Chose Haiku 5.5 and Sonnet 5.5, the first models of the tier balanced. */
    public RunFixture withModelsChosen() {
        return withTasks(RunTasksFixture.create().build());
    }

    public RunFixture withTasks(List<RunTask> tasks) {
        this.tasks = List.copyOf(tasks);
        return this;
    }

    /**
     * Used {@code model} with a thousand input and a hundred output tokens, at {@code costUsd}.
     *
     * @param costUsd {@code null} for a model without a known price
     */
    public RunFixture withUsage(String model, @Nullable String costUsd) {
        this.usage.add(new ModelUsage(
                ModelRefFixture.anthropic(model),
                new TokenUsage(1000, 100, 0, 0, 0),
                costUsd == null ? null : new BigDecimal(costUsd)));
        return this;
    }

    /**
     * A collect run whose cards a model judged: the check goes, with no model and no cards yet. What it used is given
     * by {@link #withUsage}.
     */
    public RunFixture withCardCheck() {
        this.cardsChecked = true;
        return this;
    }

    /** The model of the {@link #withCardCheck card check}. */
    public RunFixture withCardModel(String model) {
        this.cardModel = model;
        return withCardCheck();
    }

    public RunFixture withCardCounters(int judged, int rejected, int deferred, int unanswered) {
        this.cardCounters = new CardCheckCounters(judged, rejected, deferred, unanswered);
        return withCardCheck();
    }

    public RunFixture withCardOutcome(CardCheckOutcome outcome) {
        this.cardOutcome = outcome;
        return withCardCheck();
    }

    /** Asked to stop while it was running: a run of the built-in evaluation or a collect run. */
    public RunFixture stopRequested() {
        this.stopRequested = true;
        return this;
    }

    /** A run of the built-in evaluation ended for {@code reason} at {@code at}, with {@code error} when it failed. */
    public RunFixture endedAt(Instant at, StopReason reason, @Nullable String error) {
        this.finishedAt = at;
        this.finishedAMinuteLater = false;
        this.stopReason = reason;
        this.error = error;
        return this;
    }

    /** The task whose failure ended the run; goes with {@link #endedAt}. */
    public RunFixture withFailedTask(FailedTask failed) {
        this.failed = failed;
        return this;
    }

    public RunFixture withSource(String source) {
        this.source = source;
        return this;
    }

    public RunFixture withLaunchId(String launchId) {
        this.launchId = launchId;
        return this;
    }

    public RunFixture withTrigger(RunTrigger trigger) {
        this.trigger = trigger;
        return this;
    }

    /** A collect run as stored before launches existed: no launch and no trigger. */
    public RunFixture withoutLaunch() {
        this.launchId = null;
        this.trigger = null;
        return this;
    }

    public RunFixture dryRun() {
        this.dryRun = true;
        return this;
    }

    public RunFixture startedAt(Instant startedAt) {
        this.startedAt = startedAt;
        return this;
    }

    public RunFixture withMarks(RunMark... marks) {
        this.marks = List.of(marks);
        return this;
    }

    /** Errors the run survived, recorded before it ends. */
    public RunFixture withErrors(String... errors) {
        this.survivedErrors = List.of(errors);
        return this;
    }

    /** Marked blocked by the answer {@code refusal} describes, with the {@code Retry-After} given apart, if any. */
    public RunFixture blockedBy(RunRefusal refusal) {
        this.refusal = refusal;
        return this;
    }

    /** Marked blocked by an answer whose {@code Retry-After} named {@code retryAfter}. */
    public RunFixture blockedWithRetryAfter(Instant retryAfter) {
        this.retryAfter = retryAfter;
        return this;
    }

    /** A record of an evaluation stage opened by a batch of the run of the built-in evaluation {@code runId}. */
    public RunFixture withBuiltInRunId(String runId) {
        this.builtInRunId = runId;
        return this;
    }

    /** Taken by an agent that named {@code model}. */
    public RunFixture withModel(String model) {
        this.model = model;
        return this;
    }

    /** Counted as having sent {@code requests} requests and nothing else. */
    public RunFixture withRequests(int requests) {
        this.counters = new RunCounters(0, 0, 0, 0, 0, requests, 0, 0, 0, 0, null);
        return this;
    }

    /** A run whose searches returned {@code found} cards with one request. */
    public RunFixture withFound(int found) {
        this.counters = new RunCounters(found, 0, 0, 0, 0, 1, 0, 0, 0, 0, null);
        return this;
    }

    /** Waiting for {@code next}, while it goes. */
    public RunFixture waitingFor(NextAttempt next) {
        this.nextAttempt = next;
        return this;
    }

    /** With the journal of the attempts a LinkedIn run sent. */
    public RunFixture withJournal(SourceRequest... requests) {
        this.requests = List.of(requests);
        return this;
    }

    /** A run of the built-in evaluation whose steps stored {@code counters}. */
    public RunFixture withStepCounters(BuiltInCounters counters) {
        this.stepCounters = counters;
        return this;
    }

    public RunFixture withCounters(RunCounters counters) {
        this.counters = counters;
        return this;
    }

    /** Finished OK a minute after its start. */
    public RunFixture succeeded() {
        this.finishedAMinuteLater = true;
        this.finishedAt = null;
        this.error = null;
        return this;
    }

    public RunFixture succeededAt(Instant finishedAt) {
        this.finishedAt = finishedAt;
        this.finishedAMinuteLater = false;
        this.error = null;
        return this;
    }

    public RunFixture failedAt(Instant finishedAt, String error) {
        this.finishedAt = finishedAt;
        this.finishedAMinuteLater = false;
        this.error = error;
        return this;
    }

    /** Skipped at its start because {@code next} held its source, with this minimum interval. */
    public RunFixture paused(NextRun next, int minIntervalMinutes) {
        this.pausedBy = next;
        this.pausedInterval = minIntervalMinutes;
        return this;
    }

    public Run build() {
        String launch = launchId;
        RunTrigger startedBy = trigger;
        String collected = source;
        if (stage == RunStage.EVALUATE) {
            return buildBuiltIn();
        }
        if (stage == RunStage.CV) {
            return buildCvAdvice();
        }
        Run run = launch != null && startedBy != null && collected != null
                ? Run.startCollect(collected, dryRun, launch, startedBy, startedAt)
                : started();
        RunCounters counted = counters;
        if (counted != null) {
            run.count(counted);
        }
        marks.forEach(run::mark);
        survivedErrors.forEach(run::addError);
        if (!requests.isEmpty()) {
            run.recordRequests(requests);
        }
        NextAttempt next = nextAttempt;
        if (next != null) {
            run.planNext(next);
        }
        String named = model;
        if (named != null) {
            run.takenBy(named);
        }
        Instant asked = retryAfter;
        RunRefusal refused = refusal;
        if (refused != null) {
            run.blocked(asked, refused);
        } else if (asked != null) {
            run.blocked(asked);
        }
        if (cardsChecked) {
            checkCards(run);
        }
        if (stopRequested) {
            run.requestStop();
        }
        Instant finished = finishedAMinuteLater ? startedAt.plus(Duration.ofMinutes(1)) : finishedAt;
        String failure = error;
        NextRun held = pausedBy;
        if (held != null) {
            run.skipPaused(held, pausedInterval, "The source is skipped", startedAt);
        } else if (finished != null && failure != null) {
            run.fail(failure, finished);
        } else if (finished != null) {
            run.succeed(finished);
        }
        return run;
    }

    private void checkCards(Run run) {
        run.startCardCheck();
        String chosenModel = cardModel;
        if (chosenModel != null) {
            run.chooseCardModel(ModelRefFixture.anthropic(chosenModel), ModelTableFixture.effortOf(chosenModel));
        }
        usage.forEach(used -> run.used(used.model(), used.tokens(), used.costUsd()));
        run.cardChecked(cardCounters);
        CardCheckOutcome ended = cardOutcome;
        if (ended != null) {
            run.endCardCheck(ended);
        }
    }

    private Run started() {
        String opener = builtInRunId;
        return opener == null ? Run.start(stage, source, dryRun, startedAt) : Run.startStage(stage, opener, startedAt);
    }

    private Run buildCvAdvice() {
        Run run = Run.startCvAdvice(
                CvAdviceRun.started(vacancyId, cvId, ProviderKind.ANTHROPIC, tier),
                trigger == null ? RunTrigger.MANUAL : trigger,
                startedAt);
        String named = model;
        if (named != null) {
            run.chooseModel(named, ModelTableFixture.effortOf(named), false);
        }
        usage.forEach(used -> run.used(used.model(), used.tokens(), used.costUsd()));
        StopReason reason = stopReason;
        if (finishedAt != null) {
            run.end(reason == null ? StopReason.DONE : reason, error, finishedAt);
        }
        return run;
    }

    private Run buildBuiltIn() {
        Run run = Run.startBuiltIn(ProviderKind.ANTHROPIC, tier, limits, startedAt);
        RunCounters counted = counters;
        if (counted != null) {
            run.count(counted);
        }
        if (!tasks.isEmpty()) {
            run.chooseModels(tasks);
        }
        run.counted(stepCounters);
        usage.forEach(used -> run.used(used.model(), used.tokens(), used.costUsd()));
        if (stopRequested) {
            run.requestStop();
        }
        Instant finished = finishedAMinuteLater ? startedAt.plus(Duration.ofMinutes(1)) : finishedAt;
        StopReason reason = stopReason;
        if (finished != null) {
            run.end(reason == null ? StopReason.DONE : reason, error, finished, failed);
        }
        return run;
    }
}
