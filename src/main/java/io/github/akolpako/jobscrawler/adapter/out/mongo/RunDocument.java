package io.github.akolpako.jobscrawler.adapter.out.mongo;

import io.github.akolpako.jobscrawler.adapter.out.mongo.ModelSettingsDocument.LimitsDocument;
import io.github.akolpako.jobscrawler.domain.model.AiTask;
import io.github.akolpako.jobscrawler.domain.model.Effort;
import io.github.akolpako.jobscrawler.domain.model.ModelRef;
import io.github.akolpako.jobscrawler.domain.model.ModelTier;
import io.github.akolpako.jobscrawler.domain.model.ProviderKind;
import io.github.akolpako.jobscrawler.domain.model.TaskProblem;
import io.github.akolpako.jobscrawler.domain.model.TokenUsage;
import io.github.akolpako.jobscrawler.domain.run.BuiltInCounters;
import io.github.akolpako.jobscrawler.domain.run.BuiltInEvaluation;
import io.github.akolpako.jobscrawler.domain.run.BuiltInEvaluation.Progress;
import io.github.akolpako.jobscrawler.domain.run.CardCheckCounters;
import io.github.akolpako.jobscrawler.domain.run.CardCheckOutcome;
import io.github.akolpako.jobscrawler.domain.run.CardCheckRun;
import io.github.akolpako.jobscrawler.domain.run.CvAdviceRun;
import io.github.akolpako.jobscrawler.domain.run.FailedTask;
import io.github.akolpako.jobscrawler.domain.run.ModelUsage;
import io.github.akolpako.jobscrawler.domain.run.NextAttempt;
import io.github.akolpako.jobscrawler.domain.run.NextRun;
import io.github.akolpako.jobscrawler.domain.run.RefusedVacancy;
import io.github.akolpako.jobscrawler.domain.run.RequestEndpoint;
import io.github.akolpako.jobscrawler.domain.run.RequestOutcome;
import io.github.akolpako.jobscrawler.domain.run.RequestSearch;
import io.github.akolpako.jobscrawler.domain.run.Run;
import io.github.akolpako.jobscrawler.domain.run.RunCounters;
import io.github.akolpako.jobscrawler.domain.run.RunMark;
import io.github.akolpako.jobscrawler.domain.run.RunRefusal;
import io.github.akolpako.jobscrawler.domain.run.RunSnapshot;
import io.github.akolpako.jobscrawler.domain.run.RunStage;
import io.github.akolpako.jobscrawler.domain.run.RunState;
import io.github.akolpako.jobscrawler.domain.run.RunStatus;
import io.github.akolpako.jobscrawler.domain.run.RunTask;
import io.github.akolpako.jobscrawler.domain.run.RunTrigger;
import io.github.akolpako.jobscrawler.domain.run.SourceRequest;
import io.github.akolpako.jobscrawler.domain.run.StopReason;
import io.github.akolpako.jobscrawler.domain.run.WaitReason;
import io.github.akolpako.jobscrawler.domain.shared.InvalidValueException;
import java.math.BigDecimal;
import java.time.Duration;
import java.time.Instant;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Objects;
import org.bson.types.Decimal128;
import org.jspecify.annotations.Nullable;
import org.springframework.data.annotation.Id;
import org.springframework.data.annotation.Version;
import org.springframework.data.mongodb.core.mapping.Document;
import org.springframework.data.mongodb.core.mapping.Field;

/**
 * @param launchId        absent for evaluation runs and collect runs stored before launches existed
 * @param trigger         absent for evaluation runs; an older collect run reads as {@code manual}
 * @param lastSubmittedAt absent for collect runs and evaluation runs nobody submitted to
 * @param retryAfter      absent unless a site blocked the run with a readable {@code Retry-After}, and in runs
 *                        stored before it existed
 * @param refusal         absent unless a site blocked or throttled the run, and in runs blocked before it existed
 * @param model           absent for collect runs, evaluation runs whose agent named no model and runs stored
 *                        before it existed
 * @param builtInRunId    the run of the built-in evaluation that opened a record of the stage {@code filter} or
 *                        {@code rating}; absent when the agent opened it, for other stages and in runs stored before it
 *                        existed
 * @param builtIn         exactly in a run of the stage {@code evaluate}
 * @param cvAdvice        exactly in a run of the stage {@code cv}
 * @param cardCheck       only in a collect run whose cards a model judged; absent in runs stored before it existed
 * @param requests        the attempts a LinkedIn run sent; absent in every other run and in runs stored before it
 *                        existed
 * @param nextAttempt     the attempt a running collect run waits for; absent in every other run, between two attempts
 *                        and in runs stored before it existed
 * @param stopRequested   {@code true} in a running collect run the user asked to stop; absent in every other run and in
 *                        runs stored before it existed
 * @param pause           exactly in a collect run skipped because its source was paused; absent in every other run and
 *                        in runs skipped before it existed
 * @param version the optimistic lock version; {@code null} only in a document stored before versioning, until the
 *                startup sets it to 0
 */
@Document(RunDocument.COLLECTION)
public record RunDocument(
        @Id String id,
        String stage,
        @Nullable String source,
        boolean dryRun,
        @Nullable String launchId,
        @Nullable String trigger,
        String status,
        CountersDocument counters,
        List<String> marks,
        List<String> errors,
        Instant startedAt,
        @Nullable Instant finishedAt,
        @Nullable Instant lastSubmittedAt,
        @Nullable Instant retryAfter,
        @Nullable RefusalDocument refusal,
        @Nullable String model,
        @Nullable String builtInRunId,
        @Nullable BuiltInDocument builtIn,
        @Nullable CvAdviceDocument cvAdvice,
        @Nullable CardCheckDocument cardCheck,
        @Nullable List<RequestDocument> requests,
        @Nullable NextAttemptDocument nextAttempt,
        @Nullable Boolean stopRequested,
        @Nullable PauseDocument pause,
        @Version @Nullable Long version) {

    public static final String COLLECTION = "runs";

    public static RunDocument from(Run run, String id) {
        return new RunDocument(
                id,
                Keys.of(run.stage()),
                run.source(),
                run.dryRun(),
                run.launchId(),
                Keys.ofNullable(run.trigger()),
                Keys.of(run.status()),
                CountersDocument.from(run),
                run.marks().stream().map(Keys::of).toList(),
                run.errors(),
                run.startedAt(),
                run.finishedAt().orElse(null),
                run.lastSubmittedAt(),
                run.retryAfter(),
                RefusalDocument.from(run.refusal()),
                run.model(),
                run.builtInRunId(),
                run.builtIn().map(BuiltInDocument::from).orElse(null),
                run.cvAdvice().map(CvAdviceDocument::from).orElse(null),
                run.cardCheck().map(CardCheckDocument::from).orElse(null),
                run.requests().isEmpty()
                        ? null
                        : run.requests().stream().map(RequestDocument::from).toList(),
                NextAttemptDocument.from(run.state()),
                run.state() instanceof RunState.Running running && running.stopRequested() ? true : null,
                PauseDocument.from(run.state()),
                run.version());
    }

    private RunState state() {
        RunStatus parsed = Keys.parse(RunStatus.class, status);
        Instant end = finishedAt;
        if ((parsed == RunStatus.RUNNING) != (end == null)) {
            throw new IllegalArgumentException("Run " + id + " is " + status + (end == null ? " without" : " with")
                    + " finishedAt: a run has it exactly when it is no longer running");
        }
        PauseDocument paused = pause;
        if (paused != null && (parsed != RunStatus.FAILED || end == null)) {
            throw new IllegalArgumentException(
                    "Run " + id + " is " + status + " but has a pause: only a failed run has");
        }
        if (end != null) {
            return paused == null ? new RunState.Finished(parsed, end) : paused.toDomain(end);
        }
        NextAttemptDocument next = nextAttempt;
        return new RunState.Running(next == null ? null : next.toDomain(), Boolean.TRUE.equals(stopRequested));
    }

    public Run toDomain() {
        return toDomain(version);
    }

    /**
     * The run of a list, read with only the last of its {@code requests}. It has no version, so that a write of it,
     * which would lose the others, is refused.
     */
    public Run toListed() {
        return toDomain(null);
    }

    private Run toDomain(@Nullable Long readVersion) {
        RunStage parsedStage = Keys.parse(RunStage.class, stage);
        RunTrigger parsedTrigger = Keys.parseNullable(RunTrigger.class, trigger);
        if (parsedTrigger == null && parsedStage == RunStage.COLLECT) {
            parsedTrigger = RunTrigger.MANUAL;
        }
        return Run.restore(new RunSnapshot(
                id,
                parsedStage,
                source,
                dryRun,
                launchId,
                parsedTrigger,
                state(),
                counters.toDomain(),
                new LinkedHashSet<>(marks.stream()
                        .map(key -> Keys.parse(RunMark.class, key))
                        .toList()),
                errors,
                startedAt,
                lastSubmittedAt,
                retryAfter,
                refusal == null ? null : refusal.toDomain(),
                model,
                builtInRunId,
                builtIn == null ? null : builtIn.toDomain(id),
                cvAdvice == null ? null : cvAdvice.toDomain(id),
                cardCheck == null ? null : cardCheck.toDomain(),
                readVersion,
                storedRequests()));
    }

    private List<SourceRequest> storedRequests() {
        List<RequestDocument> stored = requests;
        return stored == null
                ? List.of()
                : stored.stream().map(RequestDocument::toDomain).toList();
    }

    /**
     * Why a skipped run was held back.
     *
     * @param reason        {@code interval} or {@code blocked}
     * @param blockedInARow only with {@code blocked}
     * @param searchPage    only with {@code blocked}, and only when the refused request was a search
     */
    record PauseDocument(
            String reason,
            Instant allowedFrom,
            int minIntervalMinutes,
            @Nullable Integer blockedInARow,
            @Nullable Integer searchPage) {

        private static final String INTERVAL = "interval";
        private static final String BLOCKED = "blocked";

        static @Nullable PauseDocument from(RunState state) {
            if (!(state instanceof RunState.Paused paused)) {
                return null;
            }
            int minutes = paused.minIntervalMinutes();
            return switch (paused.next()) {
                case NextRun.Interval interval -> new PauseDocument(INTERVAL, interval.at(), minutes, null, null);
                case NextRun.Blocked blocked ->
                    new PauseDocument(BLOCKED, blocked.at(), minutes, blocked.inARow(), blocked.searchPage());
            };
        }

        RunState.Paused toDomain(Instant end) {
            NextRun next = switch (reason) {
                case INTERVAL -> new NextRun.Interval(allowedFrom);
                case BLOCKED ->
                    new NextRun.Blocked(
                            allowedFrom, Objects.requireNonNull(blockedInARow, "blockedInARow"), searchPage);
                default -> throw new IllegalArgumentException("Unknown reason of a pause: " + reason);
            };
            return new RunState.Paused(end, next, minIntervalMinutes);
        }
    }

    /**
     * The part of a collect run whose cards a model judged.
     *
     * @param provider absent without a {@code model}, and in runs stored before it existed
     * @param model    absent until the check chose it, and when it ended without one
     * @param outcome  absent while the check goes, and when the run ended during it
     */
    record CardCheckDocument(
            @Nullable String provider,
            @Nullable String model,
            @Nullable String effort,
            List<UsageDocument> usage,
            int judged,
            int rejected,
            int deferred,
            int unanswered,
            @Nullable String outcome) {

        static CardCheckDocument from(CardCheckRun check) {
            CardCheckCounters counters = check.counters();
            ModelRef model = check.model();
            return new CardCheckDocument(
                    model == null ? null : Keys.of(model.provider()),
                    model == null ? null : model.model(),
                    Keys.ofNullable(check.effort()),
                    check.usage().stream().map(UsageDocument::from).toList(),
                    counters.judged(),
                    counters.rejected(),
                    counters.deferred(),
                    counters.unanswered(),
                    Keys.ofNullable(check.outcome()));
        }

        CardCheckRun toDomain() {
            String asked = model;
            return new CardCheckRun(
                    asked == null ? null : new ModelRef(providerOf(provider), asked),
                    Keys.parseNullable(Effort.class, effort),
                    usage.stream().map(UsageDocument::toDomain).toList(),
                    new CardCheckCounters(judged, rejected, deferred, unanswered),
                    Keys.parseNullable(CardCheckOutcome.class, outcome));
        }
    }

    /**
     * The part of a run of the built-in evaluation, flat. The models it chose are in {@code tasks}; the six fields from
     * {@code small} to {@code largeInsteadOf} hold them in documents written before that and are not written any more.
     *
     * @param tier       the preset of the run; absent when its tasks do not share one
     * @param tasks      absent in documents with {@code small} and {@code large}
     * @param costUsd    the cost of every call together, kept for the sums of spending; absent when a price is
     *                   unknown
     * @param stopReason absent while the run goes
     */
    record BuiltInDocument(
            String provider,
            @Nullable String tier,
            @Nullable List<RunTaskDocument> tasks,
            @Nullable String small,
            @Nullable String large,
            @Nullable Boolean smallFallback,
            @Nullable Boolean largeFallback,
            @Nullable String smallInsteadOf,
            @Nullable String largeInsteadOf,
            LimitsDocument limits,
            List<UsageDocument> usage,
            @Nullable Decimal128 costUsd,
            int passed,
            int filtered,
            int places,
            int rated,
            int ratingRejected,
            int briefs,
            int briefsSkipped,
            int translated,
            @Nullable Integer translationsSkipped,
            @Nullable Integer ratedAfterPassing,
            @Nullable List<RefusedDocument> refused,
            boolean stopRequested,
            @Nullable String stopReason,
            @Nullable FailedTaskDocument failed) {

        static BuiltInDocument from(BuiltInEvaluation evaluation) {
            BigDecimal cost = evaluation.costUsd();
            return new BuiltInDocument(
                    Keys.of(evaluation.provider()),
                    Keys.ofNullable(evaluation.tier()),
                    evaluation.tasks().stream().map(RunTaskDocument::from).toList(),
                    null,
                    null,
                    null,
                    null,
                    null,
                    null,
                    LimitsDocument.from(evaluation.limits()),
                    evaluation.usage().stream().map(UsageDocument::from).toList(),
                    cost == null ? null : new Decimal128(cost),
                    evaluation.counters().passed(),
                    evaluation.counters().filtered(),
                    evaluation.counters().places(),
                    evaluation.counters().rated(),
                    evaluation.counters().ratingRejected(),
                    evaluation.counters().briefs(),
                    evaluation.counters().briefsSkipped(),
                    evaluation.counters().translated(),
                    evaluation.counters().translationsSkipped(),
                    evaluation.counters().ratedAfterPassing(),
                    evaluation.refused().stream().map(RefusedDocument::from).toList(),
                    evaluation.stopRequested(),
                    evaluation.progress() instanceof Progress.Ended ended ? Keys.of(ended.reason()) : null,
                    evaluation.findFailedTask().map(FailedTaskDocument::from).orElse(null));
        }

        // A document the domain refuses is a fault of the store, not of a client.
        BuiltInEvaluation toDomain(String runId) {
            try {
                return new BuiltInEvaluation(
                        Keys.parse(ProviderKind.class, provider),
                        Keys.parseNullable(ModelTier.class, tier),
                        limits.toDomain(),
                        tasksOf(runId),
                        usage.stream().map(UsageDocument::toDomain).toList(),
                        new BuiltInCounters(
                                passed,
                                filtered,
                                places,
                                rated,
                                ratingRejected,
                                briefs,
                                briefsSkipped,
                                translated,
                                translationsSkipped == null ? 0 : translationsSkipped,
                                ratedAfterPassing == null ? 0 : ratedAfterPassing),
                        refused == null
                                ? List.of()
                                : refused.stream()
                                        .map(RefusedDocument::toDomain)
                                        .toList(),
                        progress());
            } catch (InvalidValueException e) {
                throw new IllegalStateException("Run " + runId + ": " + e.getMessage(), e);
            }
        }

        private List<RunTask> tasksOf(String runId) {
            List<RunTaskDocument> stored = tasks;
            return stored == null
                    ? tasksOfPair(runId)
                    : stored.stream().map(RunTaskDocument::toDomain).toList();
        }

        /**
         * A document written before each task had a model: the small one did the filter, the large one the rating.
         * Whether briefs were written or texts translated it does not say.
         */
        private List<RunTask> tasksOfPair(String runId) {
            String smallChosen = small;
            String largeChosen = large;
            if ((smallChosen == null) != (largeChosen == null)) {
                throw new IllegalArgumentException("Run " + runId + " chose one model of two");
            }
            if (smallChosen == null || largeChosen == null) {
                return List.of();
            }
            ProviderKind asked = Keys.parse(ProviderKind.class, provider);
            ModelRef filter = new ModelRef(asked, smallChosen);
            boolean filterFallback = fallback(smallFallback, smallInsteadOf);
            return List.of(
                    new RunTask.Chosen(AiTask.HARD_RULES, filter, null, smallInsteadOf, filterFallback),
                    new RunTask.Chosen(AiTask.REJECTION_CHECK, filter, null, smallInsteadOf, filterFallback),
                    new RunTask.Chosen(
                            AiTask.RATING,
                            new ModelRef(asked, largeChosen),
                            null,
                            largeInsteadOf,
                            fallback(largeFallback, largeInsteadOf)));
        }

        // A document written before the flags were kept has none; its replaced model says it then.
        private static boolean fallback(@Nullable Boolean stored, @Nullable String insteadOf) {
            return stored == null ? insteadOf != null : stored || insteadOf != null;
        }

        private Progress progress() {
            String reason = stopReason;
            return reason == null
                    ? new Progress.Running(stopRequested)
                    : new Progress.Ended(
                            Keys.parse(StopReason.class, reason), failed == null ? null : failed.toDomain());
        }
    }

    /** The task whose failure stopped a run of the built-in evaluation; absent in records written before it was. */
    record FailedTaskDocument(
            String task,
            @Nullable String provider,
            @Nullable String model) {

        static FailedTaskDocument from(FailedTask failed) {
            return new FailedTaskDocument(Keys.of(failed.task()), Keys.ofNullable(failed.provider()), failed.model());
        }

        FailedTask toDomain() {
            return new FailedTask(
                    Keys.parse(AiTask.class, task), Keys.parseNullable(ProviderKind.class, provider), model);
        }
    }

    /**
     * What one task of a run worked with.
     *
     * @param provider  absent with a {@code problem}, as {@code model} and {@code fallback}
     * @param insteadOf the first model of the tier's list, when {@code model} stands in for it and it is known
     * @param problem   why the task had no model; absent when it had one
     */
    record RunTaskDocument(
            String task,
            @Nullable String provider,
            @Nullable String model,
            @Nullable String effort,
            @Nullable String insteadOf,
            @Nullable Boolean fallback,
            @Nullable String problem) {

        static RunTaskDocument from(RunTask task) {
            return switch (task) {
                case RunTask.Chosen chosen ->
                    new RunTaskDocument(
                            Keys.of(chosen.task()),
                            Keys.of(chosen.model().provider()),
                            chosen.model().model(),
                            Keys.ofNullable(chosen.effort()),
                            chosen.insteadOf(),
                            chosen.fallback(),
                            null);
                case RunTask.Blocked blocked ->
                    new RunTaskDocument(
                            Keys.of(blocked.task()), null, null, null, null, null, Keys.of(blocked.problem()));
            };
        }

        RunTask toDomain() {
            AiTask settled = Keys.parse(AiTask.class, task);
            String why = problem;
            if (why != null) {
                return new RunTask.Blocked(settled, Keys.parse(TaskProblem.class, why));
            }
            return new RunTask.Chosen(
                    settled,
                    new ModelRef(
                            Keys.parse(ProviderKind.class, Objects.requireNonNull(provider, "provider")),
                            Objects.requireNonNull(model, "model")),
                    Keys.parseNullable(Effort.class, effort),
                    insteadOf,
                    Boolean.TRUE.equals(fallback));
        }
    }

    /**
     * The part of a call for CV advice, flat as {@link BuiltInDocument}.
     *
     * @param vacancyId  only of the kind {@code vacancy}
     * @param tier       absent when the model was chosen by name
     * @param model      absent until the call chose it
     * @param effort     absent for a model without levels and in documents written before it was recorded
     * @param costUsd    kept for the sums of spending; absent when a price is unknown
     * @param stopReason absent while the call goes
     */
    record CvAdviceDocument(
            String kind,
            @Nullable String vacancyId,
            String cvId,
            String provider,
            @Nullable String tier,
            @Nullable String model,
            @Nullable String effort,
            boolean modelFallback,
            List<UsageDocument> usage,
            @Nullable Decimal128 costUsd,
            @Nullable String stopReason) {

        static CvAdviceDocument from(CvAdviceRun advice) {
            BigDecimal cost = advice.costUsd();
            StopReason reason = advice.stopReason();
            return new CvAdviceDocument(
                    Keys.of(advice.kind()),
                    advice.vacancyId(),
                    advice.cvId(),
                    Keys.of(advice.provider()),
                    Keys.ofNullable(advice.tier()),
                    advice.model(),
                    Keys.ofNullable(advice.effort()),
                    advice.modelFallback(),
                    advice.usage().stream().map(UsageDocument::from).toList(),
                    cost == null ? null : new Decimal128(cost),
                    reason == null ? null : Keys.of(reason));
        }

        // A document the domain refuses is a fault of the store, not of a client.
        CvAdviceRun toDomain(String runId) {
            try {
                return new CvAdviceRun(
                        Keys.parse(CvAdviceRun.Kind.class, kind),
                        vacancyId,
                        cvId,
                        Keys.parse(ProviderKind.class, provider),
                        Keys.parseNullable(ModelTier.class, tier),
                        model,
                        Keys.parseNullable(Effort.class, effort),
                        modelFallback,
                        usage.stream().map(UsageDocument::toDomain).toList(),
                        Keys.parseNullable(StopReason.class, stopReason));
            } catch (InvalidValueException e) {
                throw new IllegalStateException("Run " + runId + ": " + e.getMessage(), e);
            }
        }
    }

    /** A vacancy the run gave up on. */
    /** @param role absent in documents written before runs kept it, as {@code company} */
    record RefusedDocument(
            String vacancyId,
            String stage,
            int criteriaVersion,
            String reason,
            @Nullable String role,
            @Nullable String company) {

        static RefusedDocument from(RefusedVacancy refused) {
            return new RefusedDocument(
                    refused.vacancyId(),
                    Keys.of(refused.stage()),
                    refused.criteriaVersion(),
                    refused.reason(),
                    refused.role(),
                    refused.company());
        }

        RefusedVacancy toDomain() {
            return new RefusedVacancy(
                    vacancyId, Keys.parse(RunStage.class, stage), criteriaVersion, reason, role, company);
        }
    }

    // Documents written before a run kept the provider of a model are all of Anthropic, the only provider then.
    private static ProviderKind providerOf(@Nullable String stored) {
        return stored == null ? ProviderKind.ANTHROPIC : Keys.parse(ProviderKind.class, stored);
    }

    /**
     * @param provider absent in documents written before runs kept it
     * @param costUsd  absent when the price of the model is unknown
     */
    record UsageDocument(
            @Nullable String provider,
            String model,
            long inputTokens,
            long outputTokens,
            long cacheWriteTokens,
            long cacheReadTokens,
            int webSearches,
            @Nullable Decimal128 costUsd) {

        static UsageDocument from(ModelUsage usage) {
            TokenUsage tokens = usage.tokens();
            BigDecimal cost = usage.costUsd();
            return new UsageDocument(
                    Keys.of(usage.model().provider()),
                    usage.model().model(),
                    tokens.input(),
                    tokens.output(),
                    tokens.cacheWrite(),
                    tokens.cacheRead(),
                    tokens.webSearches(),
                    cost == null ? null : new Decimal128(cost));
        }

        ModelUsage toDomain() {
            Decimal128 cost = costUsd;
            return new ModelUsage(
                    new ModelRef(providerOf(provider), model),
                    new TokenUsage(inputTokens, outputTokens, cacheWriteTokens, cacheReadTokens, webSearches),
                    cost == null ? null : cost.bigDecimalValue());
        }
    }

    /**
     * The answer that blocked a run; {@code headers} holds names only.
     *
     * @param searchPage absent when the refused request was not a search and in runs stored before it existed
     */
    record RefusalDocument(
            int request,
            long secondsFromStart,
            @Nullable List<String> headers,
            @Nullable Integer searchPage) {

        static @Nullable RefusalDocument from(@Nullable RunRefusal refusal) {
            return refusal == null
                    ? null
                    : new RefusalDocument(
                            refusal.request(), refusal.secondsFromStart(), refusal.headers(), refusal.searchPage());
        }

        RunRefusal toDomain() {
            List<String> names = headers;
            return new RunRefusal(request, secondsFromStart, names == null ? List.of() : names, searchPage);
        }
    }

    /**
     * A collection run stores {@code found} to {@code merged}, an evaluation run {@code taken}, {@code submitted} and
     * {@code rejected}; a counter not stored reads as 0, including {@code requests} of runs stored before it existed.
     * {@code rejected} is the exception: not stored means not counted, and stays so.
     */
    record CountersDocument(
            @Nullable Integer found,
            @Field("new") @Nullable Integer unseen,
            @Nullable Integer titleRejected,
            @Nullable Integer saved,
            @Nullable Integer fetched,
            @Nullable Integer requests,
            @Nullable Integer closed,
            @Nullable Integer merged,
            @Nullable Integer taken,
            @Nullable Integer submitted,
            @Nullable Integer rejected) {

        static CountersDocument from(Run run) {
            RunCounters counters = run.counters();
            if (run.stage() == RunStage.COLLECT) {
                return new CountersDocument(
                        counters.found(),
                        counters.unseen(),
                        counters.titleRejected(),
                        counters.saved(),
                        counters.fetched(),
                        counters.requests(),
                        counters.closed(),
                        counters.merged(),
                        null,
                        null,
                        null);
            }
            return new CountersDocument(
                    null,
                    null,
                    null,
                    null,
                    null,
                    null,
                    null,
                    null,
                    counters.taken(),
                    counters.submitted(),
                    counters.rejected());
        }

        RunCounters toDomain() {
            return new RunCounters(
                    zero(found),
                    zero(unseen),
                    zero(titleRejected),
                    zero(saved),
                    zero(fetched),
                    zero(requests),
                    zero(closed),
                    zero(merged),
                    zero(taken),
                    zero(submitted),
                    rejected);
        }

        private static int zero(@Nullable Integer counter) {
            return counter == null ? 0 : counter;
        }
    }

    /**
     * One attempt a LinkedIn run sent; {@code setCookieNames} holds names only.
     *
     * @param status     absent when no answer came
     * @param fabric     absent when the answer had no {@code x-li-fabric}
     * @param pop        absent when the answer had no {@code x-li-pop}
     * @param retryAfter absent when the answer had no {@code Retry-After}
     * @param search     absent when the request was not a search and in runs stored before it existed
     * @param found      absent when the answer was no page of results and in runs stored before it existed
     */
    record RequestDocument(
            int n,
            String endpoint,
            String target,
            int attempt,
            Instant sentAt,
            long ms,
            @Nullable Integer status,
            String outcome,
            @Nullable String fabric,
            @Nullable String pop,
            @Nullable String retryAfter,
            List<String> setCookieNames,
            @Nullable SearchDocument search,
            @Nullable Integer found) {

        static RequestDocument from(SourceRequest request) {
            return new RequestDocument(
                    request.n(),
                    Keys.of(request.endpoint()),
                    request.target(),
                    request.attempt(),
                    request.sentAt(),
                    request.ms(),
                    request.status(),
                    Keys.of(request.outcome()),
                    request.fabric(),
                    request.pop(),
                    request.retryAfter(),
                    request.setCookieNames(),
                    SearchDocument.from(request.search()),
                    request.found());
        }

        SourceRequest toDomain() {
            return new SourceRequest(
                    n,
                    Keys.parse(RequestEndpoint.class, endpoint),
                    target,
                    attempt,
                    sentAt,
                    ms,
                    status,
                    Keys.parse(RequestOutcome.class, outcome),
                    fabric,
                    pop,
                    retryAfter,
                    setCookieNames,
                    search == null ? null : search.toDomain(),
                    found);
        }
    }

    /** @param location absent when the source searches the whole country */
    record SearchDocument(String keywords, @Nullable String location, int page) {

        static @Nullable SearchDocument from(@Nullable RequestSearch search) {
            return search == null ? null : new SearchDocument(search.keywords(), search.location(), search.page());
        }

        RequestSearch toDomain() {
            return new RequestSearch(keywords, location, page);
        }
    }

    /**
     * @param pauseMs absent in a run stored before it existed
     * @param search  absent when the request is not a search
     */
    record NextAttemptDocument(
            String reason,
            Instant at,
            @Nullable Long pauseMs,
            String endpoint,
            String target,
            @Nullable SearchDocument search,
            int attempt) {

        static @Nullable NextAttemptDocument from(RunState state) {
            if (!(state instanceof RunState.Running(NextAttempt next, boolean ignored)) || next == null) {
                return null;
            }
            Duration pause = next.pause();
            return new NextAttemptDocument(
                    Keys.of(next.reason()),
                    next.at(),
                    pause == null ? null : pause.toMillis(),
                    Keys.of(next.endpoint()),
                    next.target(),
                    SearchDocument.from(next.search()),
                    next.attempt());
        }

        NextAttempt toDomain() {
            return new NextAttempt(
                    Keys.parse(WaitReason.class, reason),
                    at,
                    pauseMs == null ? null : Duration.ofMillis(pauseMs),
                    Keys.parse(RequestEndpoint.class, endpoint),
                    target,
                    search == null ? null : search.toDomain(),
                    attempt);
        }
    }
}
