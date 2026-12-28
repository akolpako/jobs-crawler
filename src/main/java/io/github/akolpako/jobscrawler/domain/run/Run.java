package io.github.akolpako.jobscrawler.domain.run;

import io.github.akolpako.jobscrawler.domain.model.AiTask;
import io.github.akolpako.jobscrawler.domain.model.Effort;
import io.github.akolpako.jobscrawler.domain.model.ModelLimits;
import io.github.akolpako.jobscrawler.domain.model.ModelRef;
import io.github.akolpako.jobscrawler.domain.model.ModelTier;
import io.github.akolpako.jobscrawler.domain.model.ProviderKind;
import io.github.akolpako.jobscrawler.domain.model.TaskProblem;
import io.github.akolpako.jobscrawler.domain.model.TokenUsage;
import io.github.akolpako.jobscrawler.domain.run.BuiltInEvaluation.Progress;
import io.github.akolpako.jobscrawler.domain.shared.IllegalTransitionException;
import io.github.akolpako.jobscrawler.domain.shared.InvalidValueException;
import io.github.akolpako.jobscrawler.domain.shared.Texts;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import org.jspecify.annotations.Nullable;

/**
 * One pass of a pipeline stage over one source, recorded from its start. A run starts
 * {@link RunStatus#RUNNING} and ends exactly once, {@link RunStatus#OK} or {@link RunStatus#FAILED}.
 */
public final class Run {

    /** The longest model name an agent may give; a model id is about 20 characters. */
    public static final int MAX_MODEL = 100;

    private final @Nullable String id;
    private final RunStage stage;
    private final @Nullable String source;
    private final boolean dryRun;
    private final @Nullable String launchId;
    private final @Nullable RunTrigger trigger;
    private final Instant startedAt;
    private final Set<RunMark> marks;
    private final List<String> errors;
    private RunState state;
    private RunCounters counters;
    private @Nullable Instant lastSubmittedAt;
    private @Nullable Instant retryAfter;
    private @Nullable RunRefusal refusal;
    private @Nullable String model;
    private final @Nullable String builtInRunId;
    private @Nullable BuiltInEvaluation builtIn;
    private @Nullable CvAdviceRun cvAdvice;
    private @Nullable CardCheckRun cardCheck;
    private @Nullable Long version;
    private List<SourceRequest> requests = List.of();

    private Run(
            @Nullable String id,
            RunStage stage,
            @Nullable String source,
            boolean dryRun,
            @Nullable String launchId,
            @Nullable RunTrigger trigger,
            RunState state,
            RunCounters counters,
            Set<RunMark> marks,
            List<String> errors,
            Instant startedAt,
            @Nullable Instant lastSubmittedAt,
            @Nullable Instant retryAfter,
            @Nullable RunRefusal refusal,
            @Nullable String model,
            @Nullable String builtInRunId,
            @Nullable BuiltInEvaluation builtIn,
            @Nullable CvAdviceRun cvAdvice,
            @Nullable CardCheckRun cardCheck,
            @Nullable Long version) {
        this.id = id;
        this.stage = Objects.requireNonNull(stage, "stage");
        this.source = source;
        this.dryRun = dryRun;
        this.launchId = launchId;
        this.trigger = trigger;
        this.lastSubmittedAt = lastSubmittedAt;
        this.retryAfter = retryAfter;
        this.refusal = refusal;
        this.model = model;
        this.state = Objects.requireNonNull(state, "state");
        this.counters = Objects.requireNonNull(counters, "counters");
        this.marks = new LinkedHashSet<>(marks);
        this.errors = new ArrayList<>(errors);
        this.startedAt = Objects.requireNonNull(startedAt, "startedAt");
        this.builtInRunId = builtInRunId;
        this.builtIn = builtIn;
        this.cvAdvice = cvAdvice;
        this.cardCheck = cardCheck;
        this.version = version;
        requireBuiltInOfItsStage();
        requireCvAdviceOfItsStage();
        if (cardCheck != null && stage != RunStage.COLLECT) {
            throw new IllegalArgumentException("Run " + id + " of stage " + stage + " has a card check");
        }
        if (builtInRunId != null && stage != RunStage.FILTER && stage != RunStage.RATING) {
            throw new IllegalArgumentException("Run " + id + " of stage " + stage + " has a built-in run");
        }
    }

    // The component exists exactly for the stage cv, for its source, and it has ended exactly when the run has.
    private void requireCvAdviceOfItsStage() {
        CvAdviceRun advice = cvAdvice;
        if ((stage == RunStage.CV) != (advice != null)) {
            throw new IllegalArgumentException("Run " + id + " of stage " + stage + (advice == null ? " lacks" : " has")
                    + " the part of CV advice");
        }
        if (advice == null) {
            return;
        }
        if (!advice.target().equals(source)) {
            throw new IllegalArgumentException(
                    "Run " + id + " of CV advice for " + advice.target() + " has source " + source);
        }
        StopReason reason = advice.stopReason();
        if ((reason != null) != state instanceof RunState.Ended
                || (reason != null && reason.status() != state.status())) {
            throw new IllegalArgumentException("Run " + id + " is " + state.status() + " but ended " + reason);
        }
    }

    // The component exists exactly for the stage evaluate, and it has ended exactly when the run has.
    private void requireBuiltInOfItsStage() {
        BuiltInEvaluation evaluation = builtIn;
        if ((stage == RunStage.EVALUATE) != (evaluation != null)) {
            throw new IllegalArgumentException("Run " + id + " of stage " + stage
                    + (evaluation == null ? " lacks" : " has") + " the part of the built-in evaluation");
        }
        if (evaluation == null) {
            return;
        }
        boolean ended = switch (evaluation.progress()) {
            case Progress.Running running -> false;
            case Progress.Ended end -> {
                if (end.reason().status() != state.status()) {
                    throw new IllegalArgumentException(
                            "Run " + id + " is " + state.status() + " but ended " + end.reason());
                }
                yield true;
            }
        };
        if (ended != state instanceof RunState.Ended) {
            throw new IllegalArgumentException(
                    "Run " + id + " is " + state.status() + (ended ? " with" : " without") + " the reason of its end");
        }
    }

    /**
     * Starts a run without a launch or a trigger, as an evaluation run is. It has no id until it is saved.
     *
     * @param source {@code null} for a stage that is not tied to one source
     */
    public static Run start(RunStage stage, @Nullable String source, boolean dryRun, Instant now) {
        return new Run(
                null,
                stage,
                source,
                dryRun,
                null,
                null,
                RunState.RUNNING,
                RunCounters.ZERO,
                Set.of(),
                List.of(),
                now,
                null,
                null,
                null,
                null,
                null,
                null,
                null,
                null,
                null);
    }

    /**
     * Starts the record of an evaluation stage. It has no id until it is saved.
     *
     * @param builtInRunId the run of the built-in evaluation whose batch opens the record; {@code null} when the
     *     agent's does
     */
    public static Run startStage(RunStage stage, @Nullable String builtInRunId, Instant now) {
        return new Run(
                null,
                stage,
                null,
                false,
                null,
                null,
                RunState.RUNNING,
                RunCounters.evaluation(0, 0, 0),
                Set.of(),
                List.of(),
                now,
                null,
                null,
                null,
                null,
                builtInRunId,
                null,
                null,
                null,
                null);
    }

    /**
     * Starts the collect run of one source in a collection. It has no id until it is saved.
     *
     * @param launchId shared by the runs of all sources of one start of the collector
     */
    public static Run startCollect(String source, boolean dryRun, String launchId, RunTrigger trigger, Instant now) {
        return new Run(
                null,
                RunStage.COLLECT,
                Texts.requireNonBlank(source, "source"),
                dryRun,
                Texts.requireNonBlank(launchId, "launchId"),
                Objects.requireNonNull(trigger, "trigger"),
                RunState.RUNNING,
                RunCounters.ZERO,
                Set.of(),
                List.of(),
                now,
                null,
                null,
                null,
                null,
                null,
                null,
                null,
                null,
                null);
    }

    /**
     * Starts a run of the built-in evaluation, started by the user. It has no id until it is saved, and no models
     * until it {@link #chooseModels chooses} them.
     */
    public static Run startBuiltIn(ProviderKind provider, @Nullable ModelTier tier, ModelLimits limits, Instant now) {
        return new Run(
                null,
                RunStage.EVALUATE,
                null,
                false,
                null,
                RunTrigger.MANUAL,
                RunState.RUNNING,
                RunCounters.ZERO,
                Set.of(),
                List.of(),
                now,
                null,
                null,
                null,
                null,
                null,
                BuiltInEvaluation.started(provider, tier, limits),
                null,
                null,
                null);
    }

    /**
     * Starts a call of the model for recommendations on the CV. It has no id until it is saved; its source is the
     * target of the call, so that the index of open runs lets one call per target go.
     */
    public static Run startCvAdvice(CvAdviceRun advice, RunTrigger trigger, Instant now) {
        return new Run(
                null,
                RunStage.CV,
                advice.target(),
                false,
                null,
                Objects.requireNonNull(trigger, "trigger"),
                RunState.RUNNING,
                RunCounters.ZERO,
                Set.of(),
                List.of(),
                now,
                null,
                null,
                null,
                null,
                null,
                null,
                advice,
                null,
                null);
    }

    /** Rebuilds a stored run. For repositories only. */
    public static Run restore(RunSnapshot stored) {
        Run run = new Run(
                Objects.requireNonNull(stored.id(), "id"),
                stored.stage(),
                stored.source(),
                stored.dryRun(),
                stored.launchId(),
                stored.trigger(),
                stored.state(),
                stored.counters(),
                stored.marks(),
                stored.errors(),
                stored.startedAt(),
                stored.lastSubmittedAt(),
                stored.retryAfter(),
                stored.refusal(),
                stored.model(),
                stored.builtInRunId(),
                stored.builtIn(),
                stored.cvAdvice(),
                stored.cardCheck(),
                stored.version());
        run.requests = List.copyOf(Objects.requireNonNull(stored.requests(), "requests"));
        return run;
    }

    public void count(RunCounters counters) {
        requireRunning();
        this.counters = Objects.requireNonNull(counters, "counters");
    }

    /**
     * Adds verdicts the agent submitted to an evaluation run: counts them and remembers when. A run that does not
     * count the filtered out ones stays so: its earlier verdicts are not among them.
     *
     * @param rejected those of {@code vacancies} the verdict filtered out
     */
    public void submitted(int vacancies, int rejected, Instant now) {
        requireRunning();
        Integer before = counters.rejected();
        counters = RunCounters.evaluation(
                counters.taken(), counters.submitted() + vacancies, before == null ? null : before + rejected);
        lastSubmittedAt = Objects.requireNonNull(now, "now");
    }

    /**
     * Checks the model an agent names for its batch.
     *
     * @throws InvalidValueException when it is blank or longer than {@value #MAX_MODEL} characters
     */
    public static String checkModel(String model) {
        String named = Texts.requireNonBlank(model, "model").strip();
        if (named.length() > MAX_MODEL) {
            throw new InvalidValueException(RunRefusalKey.MODEL_TOO_LONG.with(MAX_MODEL, named.length()));
        }
        return named;
    }

    /**
     * Records the model the agent runs on, as it named it when taking a batch. Several agents may share the run of a
     * stage: the first model named stays, so a run of one evaluation set reads as the model that set was run with.
     */
    public void takenBy(String model) {
        requireRunning();
        if (this.model == null) {
            this.model = checkModel(model);
        }
    }

    public void mark(RunMark mark) {
        requireRunning();
        marks.add(Objects.requireNonNull(mark, "mark"));
    }

    /**
     * Records that the source refused the requests: the mark {@link RunMark#BLOCKED} and the moment the site asked
     * not to come back before, when it named one.
     *
     * @param retryAfter {@code null} when the answer had no readable {@code Retry-After}
     */
    public void blocked(@Nullable Instant retryAfter) {
        mark(RunMark.BLOCKED);
        this.retryAfter = retryAfter;
    }

    /**
     * Records the block as {@link #blocked(Instant)} does, together with what is known of the refusing answer.
     *
     * @param retryAfter {@code null} when the answer had no readable {@code Retry-After}
     */
    public void blocked(@Nullable Instant retryAfter, RunRefusal refusal) {
        blocked(retryAfter);
        this.refusal = Objects.requireNonNull(refusal, "refusal");
    }

    /**
     * Records that the site showed its check on every attempt of one request: the mark {@link RunMark#THROTTLED} and
     * what is known of the last refusing answer.
     */
    public void throttled(RunRefusal refusal) {
        mark(RunMark.THROTTLED);
        this.refusal = Objects.requireNonNull(refusal, "refusal");
    }

    /**
     * Replaces the journal of the attempts the run has sent so far; the collector keeps it whole for the run, so each
     * write carries all of it.
     */
    public void recordRequests(List<SourceRequest> requests) {
        requireRunning();
        this.requests = List.copyOf(Objects.requireNonNull(requests, "requests"));
    }

    /**
     * Records the attempt the run sends next, with the reason it waits for it; the end of the run drops it.
     *
     * @param next {@code null} when the last attempt was answered and the next one is not known yet
     */
    public void planNext(@Nullable NextAttempt next) {
        requireRunning();
        state = new RunState.Running(next, stopRequested());
    }

    /** Records an error the run survived, such as one vacancy whose text could not be read. */
    public void addError(String error) {
        requireRunning();
        errors.add(Texts.requireNonBlank(error, "error"));
    }

    /**
     * Ends the run. A collect run asked to stop ends marked {@link RunMark#STOPPED}, also when the stop came after its
     * last check.
     *
     * @throws IllegalStateException for a run of the built-in evaluation, which ends through {@link #end}
     */
    public void succeed(Instant now) {
        requireNotBuiltIn();
        if (stopRequested()) {
            mark(RunMark.STOPPED);
        }
        finish(RunStatus.OK, now);
    }

    /**
     * Ends the run.
     *
     * @throws IllegalStateException for a run of the built-in evaluation, which ends through {@link #end}
     */
    public void fail(String error, Instant now) {
        requireNotBuiltIn();
        addError(error);
        finish(RunStatus.FAILED, now);
    }

    /**
     * Ends a collect run that sends nothing because its source is paused: failed, marked {@link RunMark#SKIPPED}.
     *
     * @param error              English, for the journal
     * @param minIntervalMinutes {@code limits.minIntervalMinutes} of the source now
     */
    public void skipPaused(NextRun next, int minIntervalMinutes, String error, Instant now) {
        requireNotBuiltIn();
        mark(RunMark.SKIPPED);
        addError(error);
        state = new RunState.Paused(now, next, minIntervalMinutes);
    }

    /** Records what tasks of a run of the built-in evaluation work with; it stays until the end of the run. */
    public void chooseModels(List<RunTask> tasks) {
        requireRunning();
        builtIn = requireBuiltIn().withTasks(tasks);
    }

    /** Records that the run goes on without {@code task}, though it had a model for it: a call showed the problem. */
    public void blockTask(AiTask task, TaskProblem problem) {
        requireRunning();
        builtIn = requireBuiltIn().blocked(new RunTask.Blocked(task, problem));
    }

    /**
     * Starts the check of the cards of a collect run by a model; it is over once it {@link #endCardCheck ends}.
     *
     * @throws IllegalStateException for a run of another stage, and for a second check
     */
    public void startCardCheck() {
        requireRunning();
        if (stage != RunStage.COLLECT || cardCheck != null) {
            throw new IllegalStateException("Run " + id + " of stage " + stage + " cannot start a card check");
        }
        cardCheck = CardCheckRun.started();
    }

    /** Records the model the card check chose; it stays until its end. */
    public void chooseCardModel(ModelRef model, @Nullable Effort effort) {
        requireRunning();
        cardCheck = requireCardCheck().withModel(model, effort);
    }

    /** Adds what became of more cards of the check. */
    public void cardChecked(CardCheckCounters more) {
        requireRunning();
        cardCheck = requireCardCheck().counted(more);
    }

    /** Ends the card check; the run goes on. */
    public void endCardCheck(CardCheckOutcome outcome) {
        requireRunning();
        cardCheck = requireCardCheck().ended(outcome);
    }

    /** Adds what one call to the provider used to the usage of its model. */
    public void used(ModelRef model, TokenUsage tokens, @Nullable BigDecimal costUsd) {
        requireRunning();
        if (stage == RunStage.COLLECT) {
            cardCheck = requireCardCheck().used(model, tokens, costUsd);
            return;
        }
        CvAdviceRun advice = cvAdvice;
        if (advice != null) {
            cvAdvice = advice.used(model, tokens, costUsd);
            return;
        }
        builtIn = requireBuiltIn().used(model, tokens, costUsd);
    }

    /** Records the model a call for CV advice chose; it stays until its end. */
    public void chooseModel(String model, @Nullable Effort effort, boolean fallback) {
        requireRunning();
        cvAdvice = requireCvAdvice().withModel(model, effort, fallback);
    }

    public boolean isRunning() {
        return status() == RunStatus.RUNNING;
    }

    /**
     * Whether the user asked a run of the built-in evaluation or a running collect run to stop; a call for CV advice
     * is never stopped.
     */
    public boolean stopRequested() {
        if (state instanceof RunState.Running running && running.stopRequested()) {
            return true;
        }
        BuiltInEvaluation evaluation = builtIn;
        return evaluation != null && evaluation.stopRequested();
    }

    /** What the calls of the run to a model cost; {@code null} when a price is unknown or the run made none. */
    public @Nullable BigDecimal modelCostUsd() {
        BuiltInEvaluation evaluation = builtIn;
        if (evaluation != null) {
            return evaluation.costUsd();
        }
        CvAdviceRun advice = cvAdvice;
        if (advice != null) {
            return advice.costUsd();
        }
        CardCheckRun cards = cardCheck;
        return cards == null ? null : cards.costUsd();
    }

    /** Adds what a step of the built-in evaluation stored. */
    public void counted(BuiltInCounters more) {
        requireRunning();
        builtIn = requireBuiltIn().counted(more);
    }

    /** Records a vacancy the built-in evaluation gave up on. */
    public void refused(RefusedVacancy vacancy) {
        requireRunning();
        builtIn = requireBuiltIn().refused(vacancy);
    }

    /**
     * Asks a run of the built-in evaluation or a collect run to stop: it ends after the call to the provider or the
     * request to the site in progress.
     *
     * @throws IllegalTransitionException when the run is over already
     */
    public void requestStop() {
        requireRunning();
        if (state instanceof RunState.Running(NextAttempt next, boolean ignored) && stage == RunStage.COLLECT) {
            state = new RunState.Running(next, true);
            return;
        }
        builtIn = requireBuiltIn().stopping();
    }

    /**
     * Takes over a stop another copy of this collect run stored meanwhile, with the version of that copy, so that this
     * copy can be written again. A copy that has already ended ok is marked {@link RunMark#STOPPED}; a failure stays
     * as it is.
     *
     * @param stored the stored copy, still running and asked to stop
     */
    public void takeOverStop(Run stored) {
        if (!Objects.equals(id(), stored.id()) || !stored.isRunning() || !stored.stopRequested()) {
            throw new IllegalArgumentException("Run " + id + " has no stop to take over from " + stored.id());
        }
        version = stored.version;
        if (isRunning()) {
            requestStop();
        } else if (status() == RunStatus.OK) {
            marks.add(RunMark.STOPPED);
        }
    }

    /**
     * Ends a run of the built-in evaluation: ok or failed and marked as the reason says. A run asked to stop that
     * ends as {@link StopReason#DONE} ends as {@link StopReason#STOPPED}: the stop came after its last check.
     *
     * @param error English, for the journal; {@code null} when there is nothing to add
     */
    public void end(StopReason given, @Nullable String error, Instant now) {
        end(given, error, now, null);
    }

    /** {@link #end(StopReason, String, Instant)} of a run the failure of a task stopped. */
    public void end(StopReason given, @Nullable String error, Instant now, @Nullable FailedTask failed) {
        requireRunning();
        CvAdviceRun advice = cvAdvice;
        BuiltInEvaluation evaluation = advice == null ? requireBuiltIn() : null;
        StopReason reason = given == StopReason.DONE && evaluation != null && evaluation.stopRequested()
                ? StopReason.STOPPED
                : given;
        if (error != null) {
            addError(error);
        }
        reason.mark().ifPresent(marks::add);
        state = new RunState.Finished(reason.status(), now);
        if (advice != null) {
            cvAdvice = advice.ended(reason);
        }
        if (evaluation != null) {
            builtIn = evaluation.ended(reason, failed);
        }
    }

    private CardCheckRun requireCardCheck() {
        CardCheckRun cards = cardCheck;
        if (cards == null) {
            throw new IllegalStateException("Run " + id + " of stage " + stage + " has no card check");
        }
        return cards;
    }

    private CvAdviceRun requireCvAdvice() {
        CvAdviceRun advice = cvAdvice;
        if (advice == null) {
            throw new IllegalStateException("Run " + id + " of stage " + stage + " is not a call for CV advice");
        }
        return advice;
    }

    private void finish(RunStatus to, Instant now) {
        requireRunning();
        state = new RunState.Finished(to, now);
    }

    private BuiltInEvaluation requireBuiltIn() {
        BuiltInEvaluation evaluation = builtIn;
        if (evaluation == null) {
            throw new IllegalStateException("Run " + id + " of stage " + stage + " is not of the built-in evaluation");
        }
        return evaluation;
    }

    private void requireNotBuiltIn() {
        if (builtIn != null || cvAdvice != null) {
            throw new IllegalStateException("Run " + id + " of the built-in evaluation ends with a reason");
        }
    }

    private void requireRunning() {
        if (state.status() != RunStatus.RUNNING) {
            throw new IllegalTransitionException(RunRefusalKey.ALREADY_FINISHED.with(
                    String.valueOf(id), state.status().toString()));
        }
    }

    /** {@code null} until the run is saved. */
    public @Nullable String id() {
        return id;
    }

    public RunStage stage() {
        return stage;
    }

    /** {@code null} for a stage that is not tied to one source. */
    public @Nullable String source() {
        return source;
    }

    /** A dry run saves nothing and never counts as a successful collection. */
    public boolean dryRun() {
        return dryRun;
    }

    /**
     * The start of the collector this run belongs to, shared by the runs of all its sources; {@code null} for an
     * evaluation run and a collect run stored before launches existed.
     */
    public @Nullable String launchId() {
        return launchId;
    }

    /** What started the collection; {@code null} for an evaluation run. */
    public @Nullable RunTrigger trigger() {
        return trigger;
    }

    /** When the agent last submitted to this evaluation run; {@code null} when nobody did, and for a collect run. */
    public @Nullable Instant lastSubmittedAt() {
        return lastSubmittedAt;
    }

    public RunStatus status() {
        return state.status();
    }

    public RunState state() {
        return state;
    }

    public RunCounters counters() {
        return counters;
    }

    public Set<RunMark> marks() {
        return Collections.unmodifiableSet(new LinkedHashSet<>(marks));
    }

    public List<String> errors() {
        return List.copyOf(errors);
    }

    public Instant startedAt() {
        return startedAt;
    }

    /** When the run ended; empty while it is {@link RunStatus#RUNNING}. */
    public Optional<Instant> finishedAt() {
        return state instanceof RunState.Ended ended ? Optional.of(ended.at()) : Optional.empty();
    }

    /**
     * When the site that blocked this run asked to come back, as its {@code Retry-After} said; {@code null} when the
     * run was not blocked or the answer did not say.
     */
    public @Nullable Instant retryAfter() {
        return retryAfter;
    }

    /**
     * The answer that blocked or throttled this run; {@code null} when the run was neither, and for a run blocked before
     * refusals were recorded.
     */
    public @Nullable RunRefusal refusal() {
        return refusal;
    }

    /**
     * The HTTP status of the answer {@link #refusal()} describes: a refusal ends the run, so it is the last attempt of
     * the journal. {@code null} when the run was not refused or is older than the journal of its source.
     */
    public @Nullable Integer refusalStatus() {
        if (refusal == null || requests.isEmpty()) {
            return null;
        }
        SourceRequest last = requests.getLast();
        return last.outcome().isRefusal() ? last.status() : null;
    }

    /**
     * The model the agent named when it took the first batch of this evaluation run; {@code null} when it named none,
     * and for a collect run.
     */
    public @Nullable String model() {
        return model;
    }

    /**
     * The run of the built-in evaluation that opened this record of an evaluation stage; {@code null} when the agent
     * opened it, and for every other stage.
     */
    public @Nullable String builtInRunId() {
        return builtInRunId;
    }

    /** What only a run of the built-in evaluation has; empty for every other stage. */
    public Optional<BuiltInEvaluation> builtIn() {
        return Optional.ofNullable(builtIn);
    }

    /** What only a call for CV advice has; empty for every other stage. */
    public Optional<CvAdviceRun> cvAdvice() {
        return Optional.ofNullable(cvAdvice);
    }

    /**
     * What only a collect run with a card check has; empty for every other run, a dry run and a collect run whose
     * source has the check off included.
     */
    public Optional<CardCheckRun> cardCheck() {
        return Optional.ofNullable(cardCheck);
    }

    /**
     * The attempts a collect run sent to its site, in the order sent; empty for every other run and for one older than
     * the journal of its source.
     * A run of a list has only the last one.
     */
    public List<SourceRequest> requests() {
        return requests;
    }

    /** The optimistic lock version of the stored run; {@code null} until the run is saved and for a run of a list. */
    public @Nullable Long version() {
        return version;
    }
}
