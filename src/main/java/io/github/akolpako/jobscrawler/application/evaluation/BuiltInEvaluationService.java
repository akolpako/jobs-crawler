package io.github.akolpako.jobscrawler.application.evaluation;

import io.github.akolpako.jobscrawler.application.model.ModelAccess;
import io.github.akolpako.jobscrawler.application.model.ModelLists;
import io.github.akolpako.jobscrawler.application.model.TaskModel;
import io.github.akolpako.jobscrawler.application.model.TaskModels;
import io.github.akolpako.jobscrawler.application.port.in.evaluation.BuiltInStatus;
import io.github.akolpako.jobscrawler.application.port.in.evaluation.BuiltInStatus.Blocker;
import io.github.akolpako.jobscrawler.application.port.in.evaluation.EndedBuiltInRun;
import io.github.akolpako.jobscrawler.application.port.in.evaluation.EvaluationActivity;
import io.github.akolpako.jobscrawler.application.port.in.evaluation.EvaluationRunningException;
import io.github.akolpako.jobscrawler.application.port.in.evaluation.RunBuiltInEvaluationUseCase;
import io.github.akolpako.jobscrawler.application.port.in.evaluation.SkippedVacancy;
import io.github.akolpako.jobscrawler.application.port.in.vacancy.UnknownVacancyException;
import io.github.akolpako.jobscrawler.application.port.out.evaluation.EvaluateLock;
import io.github.akolpako.jobscrawler.application.port.out.run.DuplicateRunException;
import io.github.akolpako.jobscrawler.domain.model.AiSettings;
import io.github.akolpako.jobscrawler.domain.model.AiStage;
import io.github.akolpako.jobscrawler.domain.model.AiTask;
import io.github.akolpako.jobscrawler.domain.model.ModelKey;
import io.github.akolpako.jobscrawler.domain.model.ModelLimits;
import io.github.akolpako.jobscrawler.domain.model.ModelRef;
import io.github.akolpako.jobscrawler.domain.model.ModelRefusal;
import io.github.akolpako.jobscrawler.domain.run.BuiltInEvaluation;
import io.github.akolpako.jobscrawler.domain.run.Run;
import io.github.akolpako.jobscrawler.domain.run.RunStage;
import io.github.akolpako.jobscrawler.domain.run.RunStatus;
import io.github.akolpako.jobscrawler.domain.shared.IllegalTransitionException;
import io.github.akolpako.jobscrawler.domain.shared.InvalidValueException;
import io.github.akolpako.jobscrawler.domain.vacancy.VacancyStatus;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.concurrent.Executor;
import java.util.concurrent.RejectedExecutionException;
import java.util.function.BooleanSupplier;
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
        AiSettings settings = settings();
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
                    Run.startBuiltIn(settings.provider(), settings.tier(), settings.limits(), journal.now()));
            run = new BuiltInRun(stored, settings, key.key(), new RunParts(models, steps, journal), held);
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
        return status(waiting::none);
    }

    @Override
    public BuiltInStatus status(List<EvaluationActivity> activity) {
        return status(() -> waiting.none(activity));
    }

    private BuiltInStatus status(BooleanSupplier nothingWaits) {
        Optional<Run> latest = journal.latest();
        Optional<Run> going = latest.filter(run -> run.status() == RunStatus.RUNNING);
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
                    null,
                    null,
                    null);
        }
        AiSettings settings = settings();
        Optional<String> unpriced = unpriced(settings);
        return new BuiltInStatus(
                BuiltInStatus.State.IDLE,
                null,
                null,
                0,
                null,
                null,
                skippedCount(),
                blocker(settings, unpriced.isPresent(), nothingWaits),
                unpriced.orElse(null),
                latest.flatMap(BuiltInEvaluationService::ended).orElse(null));
    }

    private static Optional<EndedBuiltInRun> ended(Run run) {
        String id = run.id();
        Optional<Instant> finishedAt = run.finishedAt();
        return run.builtIn()
                .filter(evaluation -> id != null && finishedAt.isPresent())
                .flatMap(evaluation -> evaluation
                        .findStopReason()
                        .map(reason -> new EndedBuiltInRun(
                                Objects.requireNonNull(id),
                                finishedAt.orElseThrow(),
                                evaluation.counters().evaluated(),
                                evaluation.costUsd(),
                                reason)));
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
        refuseResetWhileRunning();
        journal.resetRefusals();
    }

    @Override
    public void resetSkipped(String vacancyId) {
        if (steps.stores().vacancies().findById(vacancyId).isEmpty()) {
            throw new UnknownVacancyException(vacancyId);
        }
        refuseResetWhileRunning();
        if (skippedVacancies().stream().noneMatch(skipped -> skipped.vacancyId().equals(vacancyId))) {
            throw new IllegalTransitionException(BuiltInRefusal.NOT_SKIPPED.with(vacancyId));
        }
        journal.resetRefusal(vacancyId);
    }

    private void refuseResetWhileRunning() {
        if (!journal.runningIds().isEmpty()) {
            throw new IllegalTransitionException(BuiltInRefusal.RESET_WHILE_RUNNING.with());
        }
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
                                vacancy.companyId(),
                                vacancy.company(),
                                stage,
                                refusal.refused().reason(),
                                refusal.runId(),
                                refusal.at()))
                        .stream());
    }

    private @Nullable Blocker blocker(AiSettings settings, boolean unpriced, BooleanSupplier nothingWaits) {
        if (models.keys().find(settings.provider()).isEmpty()) {
            return Blocker.KEY_MISSING;
        }
        if (unpriced) {
            return Blocker.PRICE_UNKNOWN;
        }
        return nothingWaits.getAsBoolean() ? Blocker.NOTHING_WAITS : null;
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

    private AiSettings settings() {
        return models.current();
    }

    /**
     * A model chosen by hand for any task of the run the server has no price of, while the run has a limit by money:
     * one call without a price leaves the spend of the whole run unknown. A tier picks only priced models.
     */
    private Optional<String> unpriced(AiSettings settings) {
        TaskModels tasks = models.tasks();
        return Arrays.stream(AiTask.values())
                .filter(task -> task.stage() == AiStage.EVALUATE)
                .map(task -> tasks.resolve(task, settings, ModelLists.NOT_ASKED))
                .filter(TaskModel.Ready.class::isInstance)
                .map(found -> ((TaskModel.Ready) found).model())
                .filter(model -> !tasks.keepsTo(settings.limits(), model))
                .map(ModelRef::model)
                .findFirst();
    }
}
