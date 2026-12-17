package io.github.akolpako.jobscrawler.domain.run;

import java.time.Instant;
import java.util.List;
import java.util.Set;
import org.jspecify.annotations.Nullable;

/**
 * Everything stored about a run, as a repository reads it back; {@link Run#restore} checks it.
 *
 * @param source          {@code null} for a stage that is not tied to one source
 * @param launchId        {@code null} for an evaluation run and a collect run stored before launches existed
 * @param trigger         {@code null} for an evaluation run
 * @param lastSubmittedAt {@code null} for a collect run and an evaluation run nobody submitted to
 * @param retryAfter      {@code null} unless the run was blocked by an answer with a readable {@code Retry-After}
 * @param refusal         {@code null} unless the run was blocked, and for a run blocked before refusals were recorded
 * @param model           {@code null} for a collect run and an evaluation run whose agent named no model
 * @param builtInRunId    the run of the built-in evaluation that opened a record of an evaluation stage; {@code null}
 *                        when the agent opened it, and for every other stage
 * @param builtIn         exactly for a run of the stage {@link RunStage#EVALUATE}
 * @param cvAdvice        exactly for a run of the stage {@link RunStage#CV}
 * @param cardCheck       only for a collect run whose cards a model judged
 * @param version         the stored version; {@code null} for a document stored before versions existed and for a run
 *                        of a list, which is not written back
 * @param requests        the attempts the run sent to a site that keeps a journal of them; empty for every other
 *                        run and a run stored before the journal existed; only the last one for a run of a list
 */
public record RunSnapshot(
        String id,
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
        @Nullable Long version,
        List<SourceRequest> requests) {}
