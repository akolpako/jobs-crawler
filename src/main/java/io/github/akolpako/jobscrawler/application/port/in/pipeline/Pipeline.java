package io.github.akolpako.jobscrawler.application.port.in.pipeline;

import io.github.akolpako.jobscrawler.application.port.in.evaluation.BuiltInStatus;
import io.github.akolpako.jobscrawler.application.port.out.collect.SourceBadge;
import io.github.akolpako.jobscrawler.domain.run.BuiltInEvaluation;
import io.github.akolpako.jobscrawler.domain.run.FailedTask;
import io.github.akolpako.jobscrawler.domain.run.Run;
import io.github.akolpako.jobscrawler.domain.run.RunStage;
import io.github.akolpako.jobscrawler.domain.run.StopReason;
import java.time.Instant;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import org.jspecify.annotations.Nullable;

/**
 * The five stages of the pipeline with their numbers, for the strip and the Digest, and what needs the
 * user's attention. Counts are of vacancies in their current status; what dropped out is counted over all time.
 *
 * @param openVacancies vacancies still on their way: waiting for the text, the agent, the user or the application
 *                      ({@code discovered} to {@code prepared}); none that dropped out, was applied for, closed or
 *                      merged
 * @param funnel        every vacancy ever stored and where it is now
 */
public record Pipeline(
        Collect collect,
        Evaluate evaluate,
        ReviewStage review,
        Prepare prepare,
        Applied applied,
        List<Attention> attention,
        int openVacancies,
        Funnel funnel) {

    public Pipeline {
        Objects.requireNonNull(collect, "collect");
        Objects.requireNonNull(evaluate, "evaluate");
        Objects.requireNonNull(review, "review");
        Objects.requireNonNull(prepare, "prepare");
        Objects.requireNonNull(applied, "applied");
        attention = List.copyOf(attention);
        Objects.requireNonNull(funnel, "funnel");
    }

    /** The stages in pipeline order. */
    public List<Stage> stages() {
        return List.of(collect, evaluate, review, prepare, applied);
    }

    /** What every stage tells the strip. */
    public sealed interface Stage permits Collect, Evaluate, ReviewStage, Prepare, Applied {

        /** {@code collect}, {@code evaluate}, {@code review}, {@code prepare} or {@code applied}. */
        String key();

        /** Whether the stage is working now: a collection is in progress, the agent holds a batch. */
        boolean running();

        /** A source is blocked, its budget ran out, or the stage's last run failed. */
        boolean problem();

        /** Vacancies that wait for the user at this stage. */
        int waitingForUser();

        /** Vacancies that wait for the agent; {@code null} at a stage the agent has no part in. */
        @Nullable
        Integer waitingForAgent();
    }

    /**
     * @param launchId       the launch collecting now; {@code null} when nothing runs
     * @param stopping       the user asked every run still going to stop
     * @param sources        the sources collecting now
     * @param waitingForText {@code discovered}: stored cards whose text is not downloaded yet
     * @param lastRunAt      start of the latest collect run; {@code null} before the first one
     * @param titleRejected  {@code title_rejected}
     * @param companyBlocked {@code filtered} because the company is blocked
     * @param merged         {@code merged}: postings merged into an earlier vacancy
     */
    public record Collect(
            boolean running,
            @Nullable String launchId,
            boolean stopping,
            List<CollectingSource> sources,
            boolean problem,
            int waitingForText,
            @Nullable Instant lastRunAt,
            int titleRejected,
            int companyBlocked,
            int merged)
            implements Stage {

        public Collect {
            sources = List.copyOf(sources);
        }

        @Override
        public String key() {
            return "collect";
        }

        @Override
        public int waitingForUser() {
            return 0;
        }

        @Override
        public @Nullable Integer waitingForAgent() {
            return null;
        }
    }

    /** @param badge {@code null} when the source has no adapter */
    public record CollectingSource(String source, @Nullable SourceBadge badge) {

        public CollectingSource {
            Objects.requireNonNull(source, "source");
        }
    }

    /**
     * @param waitingForFilter    {@code fetched}
     * @param waitingForRating    {@code passed}
     * @param leased              of them, those in a batch the agent holds now
     * @param lastSubmittedAt     the agent's last submission to the latest run of either stage; {@code null} when
     *                            there was none
     * @param filtered            every {@code filtered} vacancy: by its card, by its text or because its company is
     *                            blocked
     * @param filteredByCriterion {@code filtered} by a hard filter, by its card or its text, by the key of the filter,
     *                            most first; a vacancy counts under each of its rules; blocked companies have no
     *                            entry, so the sum may differ from {@code filtered} either way
     * @param ratedByGroup        rated vacancies, new or decided since, by band (green, yellow, red) and those on
     *                            the watch list apart ({@code watch}), as Evaluate lists them
     * @param builtIn             the built-in evaluation: whether a run goes or could start
     */
    public record Evaluate(
            boolean running,
            boolean problem,
            int waitingForFilter,
            int waitingForRating,
            int leased,
            @Nullable Instant lastSubmittedAt,
            int filtered,
            Map<String, Integer> filteredByCriterion,
            Map<String, Integer> ratedByGroup,
            BuiltInStatus builtIn)
            implements Stage {

        public Evaluate {
            Objects.requireNonNull(builtIn, "builtIn");
            filteredByCriterion = Collections.unmodifiableMap(new LinkedHashMap<>(filteredByCriterion));
            ratedByGroup = Collections.unmodifiableMap(new LinkedHashMap<>(ratedByGroup));
        }

        @Override
        public String key() {
            return "evaluate";
        }

        @Override
        public int waitingForUser() {
            return 0;
        }

        @Override
        public Integer waitingForAgent() {
            return waitingForFilter + waitingForRating;
        }

        /** All rated vacancies, the watch list included. */
        public int rated() {
            return ratedByGroup.values().stream().mapToInt(Integer::intValue).sum();
        }
    }

    /**
     * @param byGroup    rated {@code new} vacancies by band (green, yellow, red), those on the watch list left out
     * @param watched    rated {@code new} vacancies on the watch list
     * @param rejected   {@code rejected} by the user
     * @param closed     {@code closed} by the employer before the user decided
     * @param duplicates possible duplicates: doubtful pairs the user has not merged or kept apart yet
     */
    public record ReviewStage(Map<String, Integer> byGroup, int watched, int rejected, int closed, int duplicates)
            implements Stage {

        public ReviewStage {
            byGroup = Collections.unmodifiableMap(new LinkedHashMap<>(byGroup));
        }

        @Override
        public String key() {
            return "review";
        }

        @Override
        public boolean running() {
            return false;
        }

        @Override
        public boolean problem() {
            return false;
        }

        /**
         * The new vacancies of the bands and the possible duplicates; the watch list does not wait for a decision in
         * the same way.
         */
        @Override
        public int waitingForUser() {
            return byGroup.values().stream().mapToInt(Integer::intValue).sum() + duplicates;
        }

        @Override
        public @Nullable Integer waitingForAgent() {
            return null;
        }
    }

    /**
     * Every vacancy of the stage waits for the user to send the application; preparing is optional, and only
     * vacancies of older versions are {@code preparing} or {@code prepared}.
     *
     * @param toApply {@code shortlisted}, {@code preparing} and {@code prepared}
     * @param closed  {@code closed} by the employer while it was shortlisted, in work or ready
     */
    public record Prepare(int toApply, int closed) implements Stage {

        @Override
        public String key() {
            return "prepare";
        }

        @Override
        public boolean running() {
            return false;
        }

        @Override
        public boolean problem() {
            return false;
        }

        @Override
        public int waitingForUser() {
            return toApply;
        }

        @Override
        public @Nullable Integer waitingForAgent() {
            return null;
        }
    }

    /** @param total every application, also those sent outside the pipeline */
    public record Applied(int total, int thisMonth) implements Stage {

        @Override
        public String key() {
            return "applied";
        }

        @Override
        public boolean running() {
            return false;
        }

        @Override
        public boolean problem() {
            return false;
        }

        @Override
        public int waitingForUser() {
            return 0;
        }

        @Override
        public @Nullable Integer waitingForAgent() {
            return null;
        }
    }

    /** Something the user should look at, for the list on the Digest. */
    public sealed interface Attention {}

    /** Vacancies wait to be applied to and no CV is uploaded to check against them. */
    public record CvMissing(int waiting) implements Attention {}

    /**
     * The source's last run was blocked by the site.
     *
     * @param inARow       attempts in a row that ended blocked, this one included
     * @param coolingUntil when the cooldown after the blocks lets the source be asked again
     */
    public record SourceBlocked(String source, String name, String runId, Instant at, int inARow, Instant coolingUntil)
            implements Attention {}

    /**
     * The source's last run found no card where its recent runs found some: the site may have changed its answer
     * and the adapter no longer reads it.
     */
    public record SourceEmpty(String source, String name, String runId, Instant at) implements Attention {}

    /** The source's daily request budget ran out in its last run. */
    public record BudgetSpent(String source, String name, String runId, Instant at) implements Attention {}

    /**
     * The last run of a stage failed: of a source for {@code collect}, of the stage for {@code filter} and
     * {@code rating}.
     *
     * @param source {@code null} for an evaluation run
     * @param error  the last error of the run; {@code null} when it has none
     */
    public record RunFailed(
            String runId,
            RunStage stage,
            @Nullable String source,
            @Nullable String error,
            Instant at) implements Attention {

        /** The failure of a stored run, with its last error. */
        public static RunFailed of(Run run) {
            List<String> errors = run.errors();
            return new RunFailed(
                    Objects.requireNonNull(run.id(), "stored run has no id"),
                    run.stage(),
                    run.source(),
                    errors.isEmpty() ? null : errors.getLast(),
                    run.startedAt());
        }
    }

    /**
     * The employer closed a vacancy the user had shortlisted, was preparing or had ready, in the last
     * {@value #CLOSED_DAYS} days.
     *
     * @param companyId {@code null} while the vacancy is linked to no stored company
     * @param company   the name the site gave; {@code null} when the posting hides the employer
     */
    public record ClosedInPreparation(
            String vacancyId,
            @Nullable String companyId,
            @Nullable String company,
            String role,
            Instant at) implements Attention {

        /** Chosen by the user on 15.11.2026. */
        public static final int CLOSED_DAYS = 7;
    }

    /**
     * Places wait for the user in Settings; what waits for the agent is not counted.
     *
     * @param unrecognised       spellings the agent could not mark, or whose mark the user took off
     * @param possibleDuplicates places that look like another stored place
     */
    public record PlacesWaiting(int unrecognised, int possibleDuplicates) implements Attention {}

    /** Proposals to change the rules wait in Settings for the user's answer. */
    public record ProposalsWaiting(int proposals) implements Attention {}

    /** Possible duplicates wait in Review for the user to merge them or keep them apart. */
    public record DuplicatesWaiting(int pairs) implements Attention {}

    /**
     * The latest run of the built-in evaluation failed, and no run started since.
     *
     * @param error the last error of the run; {@code null} when it has none
     */
    public record EvaluationFailed(
            String runId,
            StopReason reason,
            @Nullable String error,
            Instant at,
            @Nullable FailedTask failed) implements Attention {

        /** The failure of a stored run that ended. */
        public static EvaluationFailed of(Run run) {
            List<String> errors = run.errors();
            if (!(run.builtIn().map(BuiltInEvaluation::progress).orElse(null)
                    instanceof BuiltInEvaluation.Progress.Ended ended)) {
                throw new IllegalArgumentException("Run " + run.id() + " is no ended run of the built-in evaluation");
            }
            return new EvaluationFailed(
                    Objects.requireNonNull(run.id(), "stored run has no id"),
                    ended.reason(),
                    errors.isEmpty() ? null : errors.getLast(),
                    run.finishedAt().orElse(run.startedAt()),
                    ended.failed());
        }
    }

    /** Vacancies wait for the agent and no evaluation is running: time for {@code /jobs evaluate}. */
    public record AgentQueue(int waiting) implements Attention {}
}
