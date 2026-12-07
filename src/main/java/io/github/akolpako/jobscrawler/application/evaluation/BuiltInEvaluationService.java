package io.github.akolpako.jobscrawler.application.evaluation;

import io.github.akolpako.jobscrawler.application.model.ModelAccess;
import io.github.akolpako.jobscrawler.application.port.in.evaluation.BuiltInStatus;
import io.github.akolpako.jobscrawler.application.port.in.evaluation.BuiltInStatus.Blocker;
import io.github.akolpako.jobscrawler.application.port.in.evaluation.EvaluationRunningException;
import io.github.akolpako.jobscrawler.application.port.in.evaluation.RunBuiltInEvaluationUseCase;
import io.github.akolpako.jobscrawler.application.port.in.evaluation.SkippedVacancy;
import io.github.akolpako.jobscrawler.application.port.out.evaluation.EvaluateLock;
import io.github.akolpako.jobscrawler.application.port.out.run.DuplicateRunException;
import io.github.akolpako.jobscrawler.domain.model.ModelChoice;
import io.github.akolpako.jobscrawler.domain.model.ModelKey;
import io.github.akolpako.jobscrawler.domain.model.ModelLimits;
import io.github.akolpako.jobscrawler.domain.model.ModelRefusal;
import io.github.akolpako.jobscrawler.domain.model.ModelSettings;
import io.github.akolpako.jobscrawler.domain.run.BuiltInEvaluation;
import io.github.akolpako.jobscrawler.domain.run.Run;
import io.github.akolpako.jobscrawler.domain.run.RunStage;
import io.github.akolpako.jobscrawler.domain.run.RunStatus;
import io.github.akolpako.jobscrawler.domain.shared.IllegalTransitionException;
import io.github.akolpako.jobscrawler.domain.shared.InvalidValueException;
import io.github.akolpako.jobscrawler.domain.vacancy.VacancyStatus;
import java.math.BigDecimal;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.Executor;
import java.util.concurrent.RejectedExecutionException;
import java.util.stream.Stream;
import org.jspecify.annotations.Nullable;

/** Starts a run of the built-in evaluation under its lock and hands it to the executor; stops it on request. */
public class BuiltInEvaluationService implements RunBuiltInEvaluationUseCase {

    private final ModelAccess models;
    private final BuiltInSteps steps;
    private final WaitingWork waiting;
    private final EvaluateLock lock;
    private final BuiltInJournal journal;
    private final Executor executor;

    public BuiltInEvaluationService(
            ModelAccess models, BuiltInSteps steps, EvaluateLock lock, BuiltInJournal journal, Executor executor) {
        this.models = models;
        this.steps = steps;
        this.waiting = steps.waiting();
        this.lock = lock;
        this.journal = journal;
        this.executor = executor;
    }

    @Override
    public String start() {
        ModelSettings settings = settings();
        ModelKey key = models.keys()
                .find(settings.provider())
                .orElseThrow(() -> new InvalidValueException(
                        ModelRefusal.KEY_MISSING.with(settings.provider().display())));
        unpriced(settings).ifPresent(model -> {
            throw new InvalidValueException(ModelRefusal.PRICE_UNKNOWN.with(model));
        });
        if (waiting.none()) {
            throw new IllegalTransitionException(BuiltInRefusal.NOTHING_WAITS.with());
        }
        EvaluateLock.Held held =
                lock.tryAcquire().orElseThrow(() -> new EvaluationRunningException(journal.runningIds()));
        BuiltInRun run;
        try {
            journal.closeInterrupted();
            Run stored = journal.insert(
                    Run.startBuiltIn(settings.provider(), settings.choice(), settings.limits(), journal.now()));
            run = new BuiltInRun(stored, key.key(), new RunParts(models, steps, journal), held);
        } catch (DuplicateRunException e) {
            held.release();
            throw new EvaluationRunningException(journal.runningIds());
        } catch (RuntimeException e) {
            held.release();
            throw e;
        }
        launch(run);
        return run.runId();
    }

    private void launch(BuiltInRun run) {
        try {
            executor.execute(run);
        } catch (RejectedExecutionException e) {
            run.abort(e);
        }
    }

    @Override
    public Optional<Run> stop(String runId) {
        Optional<Run> found = journal.find(runId);
        if (found.isEmpty()) {
            return found;
        }
        return Optional.of(journal.change(runId, run -> {
            if (run.status() != RunStatus.RUNNING) {
                throw new IllegalTransitionException(BuiltInRefusal.RUN_NOT_RUNNING.with(runId));
            }
            if (!run.builtIn().orElseThrow().stopRequested()) {
                run.requestStop();
            }
        }));
    }

    @Override
    public BuiltInStatus status() {
        Optional<Run> going = journal.latest().filter(run -> run.status() == RunStatus.RUNNING);
        if (going.isPresent()) {
            Run run = going.get();
            BuiltInEvaluation evaluation = run.builtIn().orElseThrow();
            return new BuiltInStatus(
                    evaluation.stopRequested() ? BuiltInStatus.State.STOPPING : BuiltInStatus.State.RUNNING,
                    run.id(),
                    run.startedAt(),
                    run.counters().taken(),
                    evaluation.costUsd(),
                    costLimit(evaluation.limits()),
                    skippedCount(),
                    null);
        }
        return new BuiltInStatus(BuiltInStatus.State.IDLE, null, null, 0, null, null, skippedCount(), blocker());
    }

    private static @Nullable BigDecimal costLimit(ModelLimits limits) {
        return limits.costUsd().signum() > 0 ? limits.costUsd() : null;
    }

    @Override
    public List<SkippedVacancy> skippedVacancies() {
        return steps.criteria()
                .findActive()
                .map(active -> Stream.concat(
                                waitingRefused(RunStage.FILTER, VacancyStatus.FETCHED, active.version()),
                                waitingRefused(RunStage.RATING, VacancyStatus.PASSED, active.version()))
                        .sorted(Comparator.comparing(SkippedVacancy::refusedAt)
                                .reversed()
                                .thenComparing(SkippedVacancy::vacancyId))
                        .toList())
                .orElseGet(List::of);
    }

    @Override
    public void resetSkipped() {
        if (!journal.runningIds().isEmpty()) {
            throw new IllegalTransitionException(BuiltInRefusal.RESET_WHILE_RUNNING.with());
        }
        journal.resetRefusals();
    }

    private int skippedCount() {
        return skippedVacancies().size();
    }

    /**
     * The vacancies runs of the last days gave up on with the active criteria that still wait in the queue of their
     * stage: one the agent has judged meanwhile waits no more.
     */
    private Stream<SkippedVacancy> waitingRefused(RunStage stage, VacancyStatus queue, int criteriaVersion) {
        return journal.refusedLately(stage, criteriaVersion).values().stream()
                .flatMap(refusal -> steps
                        .stores()
                        .vacancies()
                        .findById(refusal.refused().vacancyId())
                        .filter(vacancy -> vacancy.status() == queue)
                        .map(vacancy -> new SkippedVacancy(
                                refusal.refused().vacancyId(),
                                vacancy.role(),
                                vacancy.company(),
                                stage,
                                refusal.refused().reason(),
                                refusal.runId(),
                                refusal.at()))
                        .stream());
    }

    private @Nullable Blocker blocker() {
        ModelSettings settings = settings();
        if (models.keys().find(settings.provider()).isEmpty()) {
            return Blocker.KEY_MISSING;
        }
        if (unpriced(settings).isPresent()) {
            return Blocker.PRICE_UNKNOWN;
        }
        return waiting.none() ? Blocker.NOTHING_WAITS : null;
    }

    @Override
    public int failInterruptedRuns() {
        return lock.tryAcquire()
                .map(held -> {
                    try {
                        return journal.closeInterrupted();
                    } finally {
                        held.release();
                    }
                })
                .orElse(0);
    }

    private ModelSettings settings() {
        return models.settings().find().orElse(ModelSettings.DEFAULT);
    }

    /**
     * A model chosen by hand the server has no price of, while the run has a limit by money: such a run could not
     * keep to it. A tier picks only priced models.
     */
    private Optional<String> unpriced(ModelSettings settings) {
        if (!(settings.choice() instanceof ModelChoice.Manual manual)
                || settings.limits().costUsd().signum() == 0) {
            return Optional.empty();
        }
        return List.of(manual.smallModel(), manual.largeModel()).stream()
                .filter(model -> models.tables()
                        .table(settings.provider())
                        .flatMap(table -> table.find(model))
                        .isEmpty())
                .findFirst();
    }
}
