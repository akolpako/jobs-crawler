package io.github.akolpako.jobscrawler.domain.run;

import io.github.akolpako.jobscrawler.domain.shared.IllegalTransitionException;
import io.github.akolpako.jobscrawler.domain.shared.InvalidValueException;
import io.github.akolpako.jobscrawler.domain.shared.Texts;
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
    private final @Nullable Long version;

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
        this.version = version;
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
                null);
    }

    /** Rebuilds a stored run. For repositories only. */
    public static Run restore(RunSnapshot stored) {
        return new Run(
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
                stored.version());
    }

    public void count(RunCounters counters) {
        requireRunning();
        this.counters = Objects.requireNonNull(counters, "counters");
    }

    /** Adds verdicts the agent submitted to an evaluation run: counts them and remembers when. */
    public void submitted(int vacancies, Instant now) {
        requireRunning();
        counters = RunCounters.evaluation(counters.taken(), counters.submitted() + vacancies);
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

    /** Records an error the run survived, such as one vacancy whose text could not be read. */
    public void addError(String error) {
        requireRunning();
        errors.add(Texts.requireNonBlank(error, "error"));
    }

    public void succeed(Instant now) {
        finish(RunStatus.OK, now);
    }

    public void fail(String error, Instant now) {
        addError(error);
        finish(RunStatus.FAILED, now);
    }

    private void finish(RunStatus to, Instant now) {
        requireRunning();
        state = new RunState.Finished(to, now);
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
        return state instanceof RunState.Finished finished ? Optional.of(finished.at()) : Optional.empty();
    }

    /**
     * When the site that blocked this run asked to come back, as its {@code Retry-After} said; {@code null} when the
     * run was not blocked or the answer did not say.
     */
    public @Nullable Instant retryAfter() {
        return retryAfter;
    }

    /**
     * The answer that blocked this run; {@code null} when the run was not blocked, and for a run blocked before
     * refusals were recorded.
     */
    public @Nullable RunRefusal refusal() {
        return refusal;
    }

    /**
     * The model the agent named when it took the first batch of this evaluation run; {@code null} when it named none,
     * and for a collect run.
     */
    public @Nullable String model() {
        return model;
    }

    /** The optimistic lock version of the stored run; {@code null} until the run is saved. */
    public @Nullable Long version() {
        return version;
    }
}
