package io.github.akolpako.jobscrawler.adapter.out.mongo;

import io.github.akolpako.jobscrawler.domain.run.Run;
import io.github.akolpako.jobscrawler.domain.run.RunCounters;
import io.github.akolpako.jobscrawler.domain.run.RunMark;
import io.github.akolpako.jobscrawler.domain.run.RunRefusal;
import io.github.akolpako.jobscrawler.domain.run.RunSnapshot;
import io.github.akolpako.jobscrawler.domain.run.RunStage;
import io.github.akolpako.jobscrawler.domain.run.RunState;
import io.github.akolpako.jobscrawler.domain.run.RunStatus;
import io.github.akolpako.jobscrawler.domain.run.RunTrigger;
import java.time.Instant;
import java.util.LinkedHashSet;
import java.util.List;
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
 * @param refusal         absent unless a site blocked the run, and in runs blocked before it existed
 * @param model           absent for collect runs, evaluation runs whose agent named no model and runs stored
 *                        before it existed
 * @param version the optimistic lock version; {@code null} only in a document stored before versioning, until the
 *                startup sets it to 0
 */
@Document(RunDocument.COLLECTION)
record RunDocument(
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
        @Version @Nullable Long version) {

    static final String COLLECTION = "runs";

    static RunDocument from(Run run, String id) {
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
                run.version());
    }

    private RunState state() {
        RunStatus parsed = Keys.parse(RunStatus.class, status);
        Instant end = finishedAt;
        if ((parsed == RunStatus.RUNNING) != (end == null)) {
            throw new IllegalArgumentException("Run " + id + " is " + status + (end == null ? " without" : " with")
                    + " finishedAt: a run has it exactly when it is no longer running");
        }
        return end == null ? RunState.RUNNING : new RunState.Finished(parsed, end);
    }

    Run toDomain() {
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
                version));
    }

    /** The answer that blocked a run; {@code headers} holds names only. */
    record RefusalDocument(
            int request, long secondsFromStart, @Nullable List<String> headers) {

        static @Nullable RefusalDocument from(@Nullable RunRefusal refusal) {
            return refusal == null
                    ? null
                    : new RefusalDocument(refusal.request(), refusal.secondsFromStart(), refusal.headers());
        }

        RunRefusal toDomain() {
            List<String> names = headers;
            return new RunRefusal(request, secondsFromStart, names == null ? List.of() : names);
        }
    }

    /**
     * A collection run stores {@code found} to {@code closed}, an evaluation run {@code taken} and {@code submitted}
     *; a counter not stored reads as 0, including {@code requests} of runs stored before it existed.
     */
    record CountersDocument(
            @Nullable Integer found,
            @Field("new") @Nullable Integer unseen,
            @Nullable Integer titleRejected,
            @Nullable Integer saved,
            @Nullable Integer fetched,
            @Nullable Integer requests,
            @Nullable Integer closed,
            @Nullable Integer taken,
            @Nullable Integer submitted) {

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
                        null,
                        null);
            }
            return new CountersDocument(
                    null, null, null, null, null, null, null, counters.taken(), counters.submitted());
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
                    zero(taken),
                    zero(submitted));
        }

        private static int zero(@Nullable Integer counter) {
            return counter == null ? 0 : counter;
        }
    }
}
