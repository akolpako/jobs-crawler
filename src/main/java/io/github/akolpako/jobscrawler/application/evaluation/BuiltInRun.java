package io.github.akolpako.jobscrawler.application.evaluation;

import io.github.akolpako.jobscrawler.application.evaluation.calls.ModelCallRecorder;
import io.github.akolpako.jobscrawler.application.model.ModelAccess;
import io.github.akolpako.jobscrawler.application.model.RunMeter;
import io.github.akolpako.jobscrawler.application.port.out.evaluation.EvaluateLock;
import io.github.akolpako.jobscrawler.application.port.out.evaluation.ModelTarget;
import io.github.akolpako.jobscrawler.application.port.out.model.CallCancel;
import io.github.akolpako.jobscrawler.application.port.out.model.ModelTables;
import io.github.akolpako.jobscrawler.application.port.out.model.ProviderException;
import io.github.akolpako.jobscrawler.application.port.out.model.ProviderFailure;
import io.github.akolpako.jobscrawler.domain.model.ApiKey;
import io.github.akolpako.jobscrawler.domain.model.ModelChoice;
import io.github.akolpako.jobscrawler.domain.model.ModelChooser;
import io.github.akolpako.jobscrawler.domain.model.ModelLimits;
import io.github.akolpako.jobscrawler.domain.model.ModelSettings;
import io.github.akolpako.jobscrawler.domain.model.ModelTable;
import io.github.akolpako.jobscrawler.domain.model.OfferedModel;
import io.github.akolpako.jobscrawler.domain.model.ProviderKind;
import io.github.akolpako.jobscrawler.domain.model.RoleChoice;
import io.github.akolpako.jobscrawler.domain.model.TierChoice;
import io.github.akolpako.jobscrawler.domain.run.ChosenModels;
import io.github.akolpako.jobscrawler.domain.run.Run;
import io.github.akolpako.jobscrawler.domain.run.RunStage;
import io.github.akolpako.jobscrawler.domain.run.StopReason;
import java.time.Duration;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.function.Supplier;
import java.util.stream.Collectors;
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
        List<OfferedModel> offeredModels = models.keyModels().refreshModels(provider, key);
        Set<String> offered = offeredModels.stream().map(OfferedModel::id).collect(Collectors.toUnmodifiableSet());
        ChosenModels chosen = switch (choice) {
            case ModelChoice.Auto auto -> byTier(auto, offered, models.tables());
            case ModelChoice.Manual manual -> byHand(manual, offered);
        };
        if (chosen == null) {
            return;
        }
        journal.change(runId, found -> found.chooseModels(chosen));
        ModelTable table = models.tables().table(provider).orElse(null);
        RunMeter meter = new RunMeter(runId, journal, limits, table);
        ModelCallRecorder calls = journal.recorder(runId);
        CallCancel stop = meter::stopRequested;
        PassedInRun passed = new PassedInRun();
        StopReason filtered = new BuiltInFilter(
                        meter, steps, target(table, chosen.small(), stop), scope(RunStage.FILTER, passed, calls))
                .run()
                .orElse(null);
        journal.end(
                runId,
                afterFilter(
                        filtered,
                        () -> rate(meter, table, chosen, offeredModels, scope(RunStage.RATING, passed, calls))),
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

    private Optional<StopReason> rate(
            RunMeter meter,
            @Nullable ModelTable table,
            ChosenModels chosen,
            List<OfferedModel> offered,
            StepScope scope) {
        CallCancel stop = meter::stopRequested;
        String model = chosen.large();
        ModelTarget large = target(table, model, stop);
        boolean searches = steps.model().searchesWeb(provider)
                && offered.stream()
                        .filter(found -> found.id().equals(model))
                        .noneMatch(found -> Boolean.FALSE.equals(found.webSearch()));
        ModelSettings wanted = models.settings().find().orElse(ModelSettings.DEFAULT);
        RatingFollowUps followUps = new RatingFollowUps(
                new BuiltInBriefs(meter, steps, searches ? large : null, wanted.briefs()),
                new BuiltInTranslations(meter, steps, target(table, chosen.small(), stop), wanted.translate()));
        return new BuiltInRating(meter, steps, large, scope, followUps).run();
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

    /**
     * A model the table does not know is one the user chose by hand; it is made to call the tool of its answer. A
     * call waiting to retry is given up once the user asks the run to stop.
     */
    private ModelTarget target(@Nullable ModelTable table, String model, CallCancel stop) {
        return Optional.ofNullable(table)
                .flatMap(known -> known.find(model))
                .map(known -> new ModelTarget(
                        provider, key, model, known.forcedToolChoice(), known.ratingForcedToolChoice(), stop))
                .orElseGet(() -> new ModelTarget(provider, key, model, true, stop));
    }

    private @Nullable ChosenModels byTier(ModelChoice.Auto auto, Set<String> offered, ModelTables tables) {
        TierChoice tier = tables.table(provider)
                .map(table -> ModelChooser.choose(auto.tier(), table, offered))
                .orElse(new TierChoice(auto.tier(), null, null));
        RoleChoice small = tier.small();
        RoleChoice large = tier.large();
        if (small == null || large == null) {
            journal.end(
                    runId,
                    StopReason.MODEL_UNAVAILABLE,
                    "No model of the tier " + auto.tier().name().toLowerCase(Locale.ROOT)
                            + " is available to the key of " + provider.display());
            return null;
        }
        return new ChosenModels(
                small.model(),
                large.model(),
                small.fallback() ? small.preferred() : null,
                large.fallback() ? large.preferred() : null);
    }

    private @Nullable ChosenModels byHand(ModelChoice.Manual manual, Set<String> offered) {
        for (String model : List.of(manual.smallModel(), manual.largeModel())) {
            if (!offered.contains(model)) {
                journal.end(
                        runId,
                        StopReason.MODEL_UNAVAILABLE,
                        "Model " + model + " is not available to the key of " + provider.display());
                return null;
            }
        }
        return new ChosenModels(manual.smallModel(), manual.largeModel(), null, null);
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
