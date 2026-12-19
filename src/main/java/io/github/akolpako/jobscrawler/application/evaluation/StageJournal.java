package io.github.akolpako.jobscrawler.application.evaluation;

import io.github.akolpako.jobscrawler.application.port.in.evaluation.EvaluateUseCase;
import io.github.akolpako.jobscrawler.application.port.in.evaluation.EvaluationStage;
import io.github.akolpako.jobscrawler.application.port.out.run.DuplicateRunException;
import io.github.akolpako.jobscrawler.application.port.out.run.RunRepository;
import io.github.akolpako.jobscrawler.application.port.out.shared.ConcurrentUpdateException;
import io.github.akolpako.jobscrawler.application.port.out.vacancy.VacancyRepository;
import io.github.akolpako.jobscrawler.application.port.out.vacancy.Waiting;
import io.github.akolpako.jobscrawler.application.shared.OptimisticRetry;
import io.github.akolpako.jobscrawler.domain.evaluation.CriteriaVersion;
import io.github.akolpako.jobscrawler.domain.run.Run;
import io.github.akolpako.jobscrawler.domain.run.RunStatus;
import io.github.akolpako.jobscrawler.domain.shared.Actor;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.function.UnaryOperator;
import org.jspecify.annotations.Nullable;

/**
 * The running records of an evaluation stage: one of the agent and one of the built-in run going, on all instances,
 * each counting only the batches and verdicts of its own. Nobody tells the server when an evaluation starts or ends,
 * so the first batch opens the record and every call of the use case looks whether it is over: it ends {@code ok}
 * when nothing waits and no lease is live, {@code failed} when the last lease ran out while vacancies still wait, and
 * {@code ok} when the agent stopped with everything submitted.
 */
final class StageJournal {

    static final String LEASE_EXPIRED = "Lease expired: a batch was not submitted within "
            + EvaluateUseCase.LEASE_MINUTES + " minutes and vacancies are still waiting";

    /** No lease was live this long after the last submission: the agent stopped. */
    private static final Duration QUIET = Duration.ofMinutes(EvaluateUseCase.LEASE_MINUTES);

    private final RunRepository runs;
    private final VacancyRepository vacancies;
    private final StageQueue queue;

    StageJournal(RunRepository runs, VacancyRepository vacancies, StageQueue queue) {
        this.runs = runs;
        this.vacancies = vacancies;
        this.queue = queue;
    }

    /** Changes the agent's running record of the stage, opening it when there is none. */
    Run change(EvaluationStage stage, Instant now, UnaryOperator<Run> action) {
        return OptimisticRetry.call(() -> runs.update(action.apply(open(stage, null, now))));
    }

    /**
     * Counts a batch in the running record of the one who took it, opening it when there is none.
     *
     * @param builtInRunId the run of the built-in evaluation that took the batch; {@code null} for the agent
     */
    void countTaken(EvaluationStage stage, Instant now, @Nullable String builtInRunId, UnaryOperator<Run> action) {
        OptimisticRetry.run(() -> runs.update(action.apply(open(stage, builtInRunId, now))));
    }

    /**
     * Counts submitted verdicts in the running record of the one who submitted them. The verdicts of the built-in run
     * open no record: their batch did, and only one built-in run goes at a time.
     *
     * @return the record as stored; empty when the verdicts are not counted in one
     */
    Optional<Run> countSubmitted(EvaluationStage stage, Instant now, Actor by, UnaryOperator<Run> action) {
        if (by != Actor.BUILT_IN) {
            return Optional.of(change(stage, now, action));
        }
        return OptimisticRetry.call(() -> openOf(stage).stream()
                .filter(record -> record.builtInRunId() != null)
                .findFirst()
                .map(record -> runs.update(action.apply(record))));
    }

    /**
     * Corrects the count of submitted verdicts of a record by {@code more} and of those that filtered a vacancy out
     * by {@code moreRejected}, both negative for verdicts counted before they were stored and then not stored. A
     * record that ended meanwhile keeps its counts, and no record is opened for the correction.
     */
    void recount(Run counted, int more, int moreRejected, Instant now) {
        String id = idOf(counted);
        try {
            OptimisticRetry.run(() -> {
                Run run = runs.findById(id).orElse(null);
                if (run == null || run.status() != RunStatus.RUNNING) {
                    return;
                }
                run.submitted(more, moreRejected, now);
                runs.update(run);
            });
        } catch (ConcurrentUpdateException e) {
            // The record keeps being written by others; a count off by the verdicts lost meanwhile is accepted.
        }
    }

    /**
     * Ends each running record of the stage when no live lease of the stage is out and the stage is over for it:
     * nothing is left to hand out, a lease taken while it ran has run out, or nothing was submitted for {@link #QUIET}
     * (counted from the start when nothing was).
     */
    void settle(EvaluationStage stage, CriteriaVersion active, Instant now) {
        List<Run> open = openOf(stage);
        if (open.isEmpty() || leased(stage, active, now)) {
            return;
        }
        boolean empty = queue.nothingToHandOut(stage, active, now);
        for (Run record : open) {
            boolean expired = vacancies.anyLeaseRanOut(stage.queue(), record.startedAt(), now);
            if (empty || expired || agentStopped(record, now)) {
                end(idOf(record), stage, active, empty || !expired, now);
            }
        }
    }

    private boolean leased(EvaluationStage stage, CriteriaVersion active, Instant now) {
        return vacancies.countLeased(new Waiting(stage.queue(), active.version(), now)) > 0;
    }

    private static boolean agentStopped(Run open, Instant now) {
        Instant lastSubmitted = open.lastSubmittedAt();
        Instant since = lastSubmitted == null ? open.startedAt() : lastSubmitted;
        return !now.isBefore(since.plus(QUIET));
    }

    /**
     * Ends the record only when no lease of the stage is live after it is read, and writes it with the version read.
     * A batch counts its verdicts while its leases are live, so a count meanwhile fails this write instead of landing
     * in a new record.
     */
    private void end(String id, EvaluationStage stage, CriteriaVersion active, boolean ok, Instant now) {
        try {
            OptimisticRetry.run(() -> {
                Run run = runs.findById(id)
                        .filter(found -> found.status() == RunStatus.RUNNING)
                        .orElse(null);
                if (run == null || leased(stage, active, now)) {
                    return;
                }
                if (ok) {
                    run.succeed(now);
                } else {
                    run.fail(LEASE_EXPIRED, now);
                }
                runs.update(run);
            });
        } catch (ConcurrentUpdateException e) {
            // Another instance is settling or counting the same record; the next call looks again.
        }
    }

    private Run open(EvaluationStage stage, @Nullable String builtInRunId, Instant now) {
        return findOpen(stage, builtInRunId).orElseGet(() -> {
            try {
                return runs.insert(Run.startStage(stage.runStage(), builtInRunId, now));
            } catch (DuplicateRunException e) {
                return findOpen(stage, builtInRunId).orElseThrow(() -> e);
            }
        });
    }

    /** The running record of the agent ({@code builtInRunId} {@code null}) or of one built-in run. */
    private Optional<Run> findOpen(EvaluationStage stage, @Nullable String builtInRunId) {
        return openOf(stage).stream()
                .filter(run -> Objects.equals(run.builtInRunId(), builtInRunId))
                .findFirst();
    }

    private List<Run> openOf(EvaluationStage stage) {
        return runs.findByStatus(RunStatus.RUNNING).stream()
                .filter(run -> run.stage() == stage.runStage())
                .toList();
    }

    private static String idOf(Run run) {
        return Objects.requireNonNull(run.id(), "stored run has no id");
    }
}
