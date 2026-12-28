package io.github.akolpako.jobscrawler.application.evaluation;

import io.github.akolpako.jobscrawler.application.evaluation.calls.ModelCallRecorder;
import io.github.akolpako.jobscrawler.application.model.ModelAccess;
import io.github.akolpako.jobscrawler.application.model.RunMeter;
import io.github.akolpako.jobscrawler.application.model.TaskModel;
import io.github.akolpako.jobscrawler.application.port.out.evaluation.EvaluateLock;
import io.github.akolpako.jobscrawler.application.port.out.evaluation.ModelTarget;
import io.github.akolpako.jobscrawler.application.port.out.model.ProviderException;
import io.github.akolpako.jobscrawler.application.port.out.model.ProviderFailure;
import io.github.akolpako.jobscrawler.domain.model.AiSettings;
import io.github.akolpako.jobscrawler.domain.model.AiTask;
import io.github.akolpako.jobscrawler.domain.model.KnownModel;
import io.github.akolpako.jobscrawler.domain.model.ModelLimits;
import io.github.akolpako.jobscrawler.domain.model.ProviderKind;
import io.github.akolpako.jobscrawler.domain.model.TaskChoice;
import io.github.akolpako.jobscrawler.domain.model.TaskProblem;
import io.github.akolpako.jobscrawler.domain.run.FailedTask;
import io.github.akolpako.jobscrawler.domain.run.Run;
import io.github.akolpako.jobscrawler.domain.run.RunStage;
import io.github.akolpako.jobscrawler.domain.run.StopReason;
import java.time.Duration;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.function.Supplier;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * One run of the built-in evaluation in the background. It asks each provider in use for its models again, chooses
 * the model of each task and records it before the first batch; a run that lacks one it needs ends without a single
 * call to a model, and one that lacks a brief or a translation goes on without them. The choices are those of its start, whatever is saved meanwhile.
 * It holds the lock of the evaluation until it ends.
 */
final class BuiltInRun implements Runnable {

    private static final Logger log = LoggerFactory.getLogger(BuiltInRun.class);

    /** How long the runs pass over a vacancy one of them gave up on, while the criteria stay the same. */
    static final Duration REFUSED_FOR = Duration.ofDays(7);

    private final String runId;
    private final RunProviders providers;
    private final AiSettings settings;
    private final ModelLimits limits;
    private final ModelAccess models;
    private final BuiltInSteps steps;
    private final BuiltInJournal journal;
    private final EvaluateLock.Held held;

    BuiltInRun(Run run, AiSettings settings, RunProviders providers, RunParts service, EvaluateLock.Held held) {
        this.runId = Objects.requireNonNull(run.id(), "stored run has no id");
        this.settings = settings;
        this.limits = run.builtIn().orElseThrow().limits();
        this.providers = providers;
        this.models = service.models();
        this.steps = service.steps();
        this.journal = service.journal();
        this.held = held;
    }

    @Override
    public void run() {
        try {
            evaluate();
        } catch (ProviderException e) {
            StopReason reason = reasonOf(e.failure());
            if (reason == StopReason.STOPPED) {
                journal.end(runId, reason, null);
            } else {
                journal.end(runId, reason, e.getMessage(), e instanceof TaskFailure task ? failedTask(task) : null);
            }
        } catch (RuntimeException e) {
            log.error("Built-in evaluation run {} failed", runId, e);
            journal.end(runId, StopReason.FAULT, "Fault of the server: " + e);
        } finally {
            held.release();
        }
    }

    /**
     * Whether the evaluation ends when the task has no model or its provider fails: it does not work without the task,
     * or, for the rejection check, would store rejections the user wants checked.
     */
    static boolean endsTheRun(AiTask task) {
        return !task.optional() || task == AiTask.REJECTION_CHECK;
    }

    String runId() {
        return runId;
    }

    /** Ends the run when the executor did not take it. */
    void abort(RuntimeException cause) {
        try {
            journal.end(runId, StopReason.FAULT, "The executor did not take the run: " + cause);
        } finally {
            held.release();
        }
    }

    private void evaluate() {
        TaskModel hardRules = providers.resolve(AiTask.HARD_RULES, settings);
        TaskModel rejectionCheck = providers.resolve(AiTask.REJECTION_CHECK, settings);
        TaskModel rating = providers.resolve(AiTask.RATING, settings);
        List<TaskModel> needed = List.of(hardRules, rejectionCheck, rating);
        Optional<TaskModel.Blocked> blocked = needed.stream()
                .filter(TaskModel.Blocked.class::isInstance)
                .map(TaskModel.Blocked.class::cast)
                .findFirst();
        record(needed);
        if (blocked.isPresent()) {
            journal.end(
                    runId,
                    StopReason.MODEL_UNAVAILABLE,
                    lineOf(blocked.get()),
                    failedTask(blocked.get().task()));
            return;
        }
        RunMeter meter = new RunMeter(runId, journal, limits, models.tables());
        ModelCallRecorder calls = journal.recorder(runId);
        PassedInRun passed = new PassedInRun();
        StopReason filtered = new BuiltInFilter(
                        meter,
                        steps,
                        target(hardRules, meter),
                        checking(rejectionCheck, meter),
                        scope(RunStage.FILTER, passed, calls))
                .run()
                .orElse(null);
        journal.end(
                runId,
                afterFilter(filtered, () -> rate(meter, target(rating, meter), scope(RunStage.RATING, passed, calls))),
                null);
    }

    /**
     * The limit of vacancies is one per step: a filter that reached it leaves the rating to go on, and the run ends
     * on the limit when the rating ends for no other reason.
     */
    private static StopReason afterFilter(@Nullable StopReason filtered, Supplier<Optional<StopReason>> rating) {
        if (filtered != null && filtered != StopReason.LIMIT_VACANCIES) {
            return filtered;
        }
        return rating.get().orElse(filtered == null ? StopReason.DONE : filtered);
    }

    /** Whether the briefs and the translation are wanted counts as it is now, after the filter. */
    private Optional<StopReason> rate(RunMeter meter, ModelTarget rating, StepScope scope) {
        AiSettings now = models.current();
        TaskModel briefs = resolveNow(AiTask.COMPANY_BRIEFS, now);
        TaskModel translation = resolveNow(AiTask.TRANSLATION, now);
        record(List.of(briefs, translation));
        noteLeftOut(briefs);
        noteLeftOut(translation);
        RatingFollowUps followUps = new RatingFollowUps(
                new BuiltInBriefs(
                        meter,
                        steps,
                        briefs instanceof TaskModel.Ready ? target(briefs, meter) : null,
                        !(briefs instanceof TaskModel.Off)),
                new BuiltInTranslations(
                        meter,
                        steps,
                        translation instanceof TaskModel.Ready ? target(translation, meter) : null,
                        !(translation instanceof TaskModel.Off)));
        return new BuiltInRating(meter, steps, rating, scope, followUps).run();
    }

    /**
     * The task on the model of the start of the run; one switched on since then has only the choice of now, whose
     * price the start did not check.
     */
    private TaskModel resolveNow(AiTask task, AiSettings now) {
        AiSettings chosen = now.isOff(task) || settings.isOff(task) ? now : settings;
        TaskModel found = providers.resolve(task, chosen);
        if (found instanceof TaskModel.Ready ready && !models.tasks().keepsTo(limits, ready.model())) {
            return new TaskModel.Blocked(
                    task,
                    TaskProblem.PRICE_UNKNOWN,
                    "The server knows no price of model " + ready.model().model());
        }
        return found;
    }

    /** {@code null} when the user does not want the check: the rejections are stored as the filter gave them. */
    private @Nullable ModelTarget checking(TaskModel rejectionCheck, RunMeter meter) {
        return rejectionCheck instanceof TaskModel.Off ? null : target(rejectionCheck, meter);
    }

    /** Leaves out the vacancies runs of the stage gave up on lately with the active criteria, since the last reset. */
    private StepScope scope(RunStage stage, PassedInRun passed, ModelCallRecorder calls) {
        Set<String> excluded = steps.criteria()
                .findActive()
                .map(active -> new HashSet<>(
                        journal.refusedLately(stage, active.version()).keySet()))
                .orElseGet(HashSet::new);
        return new StepScope(excluded, passed, calls);
    }

    /** An optional task without a model is left out of the run, which goes on. */
    private void noteLeftOut(TaskModel task) {
        if (task instanceof TaskModel.Blocked blocked) {
            journal.change(runId, run -> run.addError(TaskFailure.off(blocked.task(), blocked.detail())));
        }
    }

    private String lineOf(TaskModel.Blocked blocked) {
        return settings.choice(blocked.task())
                .provider()
                .map(provider -> TaskFailure.line(blocked.task(), provider, blocked.detail()))
                .orElse(blocked.detail());
    }

    private FailedTask failedTask(TaskFailure failure) {
        String model = failure.model();
        return new FailedTask(
                failure.task(), failure.provider(), model == null ? null : nameOf(failure.provider(), model));
    }

    /** A task without a model: it has a name only when the user chose it by hand. */
    private FailedTask failedTask(AiTask task) {
        TaskChoice choice = settings.choice(task);
        String model = choice instanceof TaskChoice.Fixed fixed
                ? nameOf(fixed.model().provider(), fixed.model().model())
                : null;
        return new FailedTask(task, choice.provider().orElse(null), model);
    }

    private String nameOf(ProviderKind provider, String model) {
        return models.tables()
                .table(provider)
                .flatMap(table -> table.find(model))
                .map(KnownModel::name)
                .orElse(model);
    }

    private void record(List<TaskModel> tasks) {
        if (tasks.stream().anyMatch(task -> task.recorded().isPresent())) {
            journal.change(
                    runId,
                    run -> run.chooseModels(tasks.stream()
                            .flatMap(task -> task.recorded().stream())
                            .toList()));
        }
    }

    /** A call waiting to retry is given up once the user asks the run to stop. */
    private ModelTarget target(TaskModel task, RunMeter meter) {
        return switch (task) {
            case TaskModel.Ready ready -> providers.target(ready, meter::stopRequested);
            case TaskModel.Blocked blocked -> throw new IllegalStateException(blocked.detail());
            case TaskModel.Off off -> throw new IllegalStateException("The task " + off.task() + " is off");
        };
    }

    private static StopReason reasonOf(ProviderFailure failure) {
        return switch (failure) {
            case KEY_REJECTED -> StopReason.KEY_REJECTED;
            case BILLING -> StopReason.BILLING;
            case MODEL_UNAVAILABLE -> StopReason.MODEL_UNAVAILABLE;
            case REJECTED_REQUEST, WEB_SEARCH_UNAVAILABLE -> StopReason.REJECTED_REQUEST;
            case TOO_LARGE -> StopReason.FAULT;
            case RATE_LIMITED -> StopReason.RATE_LIMITED;
            case UNAVAILABLE -> StopReason.UNAVAILABLE;
            case CANCELLED -> StopReason.STOPPED;
        };
    }
}
