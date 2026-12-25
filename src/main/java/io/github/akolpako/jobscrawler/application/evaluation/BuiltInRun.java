package io.github.akolpako.jobscrawler.application.evaluation;

import io.github.akolpako.jobscrawler.application.evaluation.calls.ModelCallRecorder;
import io.github.akolpako.jobscrawler.application.model.ModelAccess;
import io.github.akolpako.jobscrawler.application.model.ModelLists;
import io.github.akolpako.jobscrawler.application.model.RunMeter;
import io.github.akolpako.jobscrawler.application.model.TaskModel;
import io.github.akolpako.jobscrawler.application.port.out.evaluation.EvaluateLock;
import io.github.akolpako.jobscrawler.application.port.out.evaluation.ModelTarget;
import io.github.akolpako.jobscrawler.application.port.out.model.ProviderException;
import io.github.akolpako.jobscrawler.application.port.out.model.ProviderFailure;
import io.github.akolpako.jobscrawler.domain.model.AiTask;
import io.github.akolpako.jobscrawler.domain.model.ApiKey;
import io.github.akolpako.jobscrawler.domain.model.ModelChoice;
import io.github.akolpako.jobscrawler.domain.model.ModelLimits;
import io.github.akolpako.jobscrawler.domain.model.ModelSettings;
import io.github.akolpako.jobscrawler.domain.model.ProviderKind;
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
import java.util.stream.Stream;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * One run of the built-in evaluation in the background. It asks the provider for the models of the key again, chooses
 * the pair and records it before the first batch; a run that finds no model ends without a single call to a model.
 * It holds the lock of the evaluation until it ends.
 */
final class BuiltInRun implements Runnable {

    private static final Logger log = LoggerFactory.getLogger(BuiltInRun.class);

    /** How long the runs pass over a vacancy one of them gave up on, while the criteria stay the same. */
    static final Duration REFUSED_FOR = Duration.ofDays(7);

    private final String runId;
    private final ProviderKind provider;
    private final ApiKey key;
    private final ModelChoice choice;
    private final ModelLimits limits;
    private final ModelAccess models;
    private final BuiltInSteps steps;
    private final BuiltInJournal journal;
    private final EvaluateLock.Held held;

    BuiltInRun(Run run, ApiKey key, RunParts service, EvaluateLock.Held held) {
        this.runId = Objects.requireNonNull(run.id(), "stored run has no id");
        this.provider = run.builtIn().orElseThrow().provider();
        this.choice = run.builtIn().orElseThrow().choice();
        this.limits = run.builtIn().orElseThrow().limits();
        this.key = key;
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
            journal.end(runId, reason, reason == StopReason.STOPPED ? null : e.getMessage());
        } catch (RuntimeException e) {
            log.error("Built-in evaluation run {} failed", runId, e);
            journal.end(runId, StopReason.FAULT, "Fault of the server: " + e);
        } finally {
            held.release();
        }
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
        ModelLists lists = ModelLists.of(
                provider,
                models.keyModels().refreshModels(provider, key),
                steps.model().searchesWeb(provider));
        TaskModel hardRules = resolve(AiTask.HARD_RULES, lists);
        TaskModel rejectionCheck = resolve(AiTask.REJECTION_CHECK, lists);
        TaskModel rating = resolve(AiTask.RATING, lists);
        List<TaskModel> needed = List.of(hardRules, rejectionCheck, rating);
        Optional<TaskModel.Blocked> blocked = needed.stream()
                .filter(TaskModel.Blocked.class::isInstance)
                .map(TaskModel.Blocked.class::cast)
                .findFirst();
        if (blocked.isPresent()) {
            journal.end(runId, StopReason.MODEL_UNAVAILABLE, blocked.get().detail());
            return;
        }
        record(needed);
        RunMeter meter = new RunMeter(runId, journal, limits, models.tables());
        ModelCallRecorder calls = journal.recorder(runId);
        PassedInRun passed = new PassedInRun();
        StopReason filtered = new BuiltInFilter(
                        meter,
                        steps,
                        target(hardRules, meter),
                        target(rejectionCheck, meter),
                        scope(RunStage.FILTER, passed, calls))
                .run()
                .orElse(null);
        journal.end(
                runId,
                afterFilter(
                        filtered,
                        () -> rate(meter, target(rating, meter), lists, scope(RunStage.RATING, passed, calls))),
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

    /** The switches of the briefs and the translation count as they are now, after the filter. */
    private Optional<StopReason> rate(RunMeter meter, ModelTarget rating, ModelLists lists, StepScope scope) {
        ModelSettings wanted = models.settings().find().orElse(ModelSettings.DEFAULT);
        TaskModel briefs = resolve(AiTask.COMPANY_BRIEFS, lists);
        TaskModel translation = resolve(AiTask.TRANSLATION, lists);
        record(Stream.concat(
                        wanted.briefs() ? Stream.of(briefs) : Stream.empty(),
                        wanted.translate() ? Stream.of(translation) : Stream.empty())
                .toList());
        RatingFollowUps followUps = new RatingFollowUps(
                new BuiltInBriefs(
                        meter,
                        steps,
                        briefs instanceof TaskModel.Ready ? target(briefs, meter) : null,
                        wanted.briefs()),
                new BuiltInTranslations(meter, steps, target(translation, meter), wanted.translate()));
        return new BuiltInRating(meter, steps, rating, scope, followUps).run();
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

    private TaskModel resolve(AiTask task, ModelLists lists) {
        return models.tasks().resolve(task, provider, choice, lists);
    }

    private void record(List<TaskModel> tasks) {
        if (!tasks.isEmpty()) {
            journal.change(
                    runId,
                    run -> run.chooseModels(
                            tasks.stream().map(TaskModel::recorded).toList()));
        }
    }

    /** A call waiting to retry is given up once the user asks the run to stop. */
    private ModelTarget target(TaskModel task, RunMeter meter) {
        return switch (task) {
            case TaskModel.Ready ready -> models.tasks().target(ready.model(), key, meter::stopRequested);
            case TaskModel.Blocked blocked -> throw new IllegalStateException(blocked.detail());
        };
    }

    private static StopReason reasonOf(ProviderFailure failure) {
        return switch (failure) {
            case KEY_REJECTED -> StopReason.KEY_REJECTED;
            case BILLING -> StopReason.BILLING;
            case MODEL_UNAVAILABLE -> StopReason.MODEL_UNAVAILABLE;
            case REJECTED_REQUEST -> StopReason.REJECTED_REQUEST;
            case TOO_LARGE -> StopReason.FAULT;
            case RATE_LIMITED -> StopReason.RATE_LIMITED;
            case UNAVAILABLE -> StopReason.UNAVAILABLE;
            case CANCELLED -> StopReason.STOPPED;
        };
    }
}
