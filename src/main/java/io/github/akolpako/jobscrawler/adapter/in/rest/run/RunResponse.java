package io.github.akolpako.jobscrawler.adapter.in.rest.run;

import io.github.akolpako.jobscrawler.adapter.in.rest.shared.ApiKeys;
import io.github.akolpako.jobscrawler.adapter.in.rest.shared.KeysOf;
import io.github.akolpako.jobscrawler.domain.run.Run;
import io.github.akolpako.jobscrawler.domain.run.RunMark;
import io.github.akolpako.jobscrawler.domain.run.RunStage;
import io.github.akolpako.jobscrawler.domain.run.RunStatus;
import io.github.akolpako.jobscrawler.domain.run.RunTrigger;
import java.time.Instant;
import java.util.List;
import java.util.Objects;
import org.jspecify.annotations.Nullable;

/**
 * A run of the journal.
 *
 * @param source     {@code null} for a stage that is not tied to one source
 * @param launchId   the start of the collector a collect run belongs to; {@code null} for an evaluation run and a
 *                   collect run stored before launches existed
 * @param trigger    what started a collection; {@code null} for an evaluation run
 * @param stopRequested the user asked the run to stop and it goes on until the request to the site or the call to the
 *                   model in progress is over; {@code false} once it ended
 * @param finishedAt {@code null} while the run is {@code running}
 * @param refusal    the answer that blocked or throttled the run; {@code null} unless a site did, and for a run
 *                   blocked before refusals were recorded
 * @param model      the model the evaluating agent named; {@code null} for a collect run, a run of the built-in
 *                   evaluation and when the agent named none
 * @param builtInRunId the run of the built-in evaluation that opened this record of the step {@code filter} or
 *                   {@code rating}; {@code null} when the agent opened it, and for every other stage
 * @param builtIn    the models, limits, usage and end of a run of the built-in evaluation ({@code evaluate});
 *                   {@code null} for every other stage
 * @param cvAdvice   the target, model, usage and end of a call for CV advice ({@code cv}); {@code null} for every
 *                   other stage
 * @param cardCheck  the model, usage, counts and end of the card check of a collect run; {@code null} for every
 *                   other run and a collect run that checked no cards
 * @param pause      why a collect run was skipped without a request; {@code null} for every other run, a run skipped
 *                   because the collection did not start and a run stored before this was recorded
 */
public record RunResponse(
        String id,
        @KeysOf(RunStage.class) String stage,
        @Nullable String source,
        boolean dryRun,
        @Nullable String launchId,
        @KeysOf(RunTrigger.class) @Nullable String trigger,
        @KeysOf(RunStatus.class) String status,
        boolean stopRequested,
        RunCountersBody counters,
        @KeysOf(RunMark.class) List<String> marks,
        List<String> errors,
        Instant startedAt,
        @Nullable Instant finishedAt,
        @Nullable RunRefusalBody refusal,
        @Nullable String model,
        @Nullable String builtInRunId,
        @Nullable BuiltInRunBody builtIn,
        @Nullable CvAdviceRunBody cvAdvice,
        @Nullable CardCheckRunBody cardCheck,
        @Nullable RunPauseBody pause) {

    public static RunResponse from(Run run) {
        return new RunResponse(
                Objects.requireNonNull(run.id(), "stored run has no id"),
                ApiKeys.of(run.stage()),
                run.source(),
                run.dryRun(),
                run.launchId(),
                ApiKeys.ofNullable(run.trigger()),
                ApiKeys.of(run.status()),
                run.isRunning() && run.stopRequested(),
                RunCountersBody.from(run.counters()),
                run.marks().stream().map(ApiKeys::of).toList(),
                run.errors(),
                run.startedAt(),
                run.finishedAt().orElse(null),
                RunRefusalBody.from(run),
                run.model(),
                run.builtInRunId(),
                run.builtIn().map(BuiltInRunBody::from).orElse(null),
                run.cvAdvice().map(CvAdviceRunBody::from).orElse(null),
                run.cardCheck().map(CardCheckRunBody::from).orElse(null),
                RunPauseBody.from(run));
    }
}
