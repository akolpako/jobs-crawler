package io.github.akolpako.jobscrawler.application.evaluation;

import io.github.akolpako.jobscrawler.application.port.out.evaluation.EvaluateLock;
import io.github.akolpako.jobscrawler.application.port.out.model.ModelTables;
import io.github.akolpako.jobscrawler.application.port.out.model.ProviderException;
import io.github.akolpako.jobscrawler.application.port.out.model.ProviderFailure;
import io.github.akolpako.jobscrawler.domain.model.ApiKey;
import io.github.akolpako.jobscrawler.domain.model.ModelChoice;
import io.github.akolpako.jobscrawler.domain.model.ModelChooser;
import io.github.akolpako.jobscrawler.domain.model.OfferedModel;
import io.github.akolpako.jobscrawler.domain.model.ProviderKind;
import io.github.akolpako.jobscrawler.domain.model.RoleChoice;
import io.github.akolpako.jobscrawler.domain.model.TierChoice;
import io.github.akolpako.jobscrawler.domain.run.ChosenModels;
import io.github.akolpako.jobscrawler.domain.run.Run;
import io.github.akolpako.jobscrawler.domain.run.StopReason;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.Set;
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

    private final String runId;
    private final ProviderKind provider;
    private final ApiKey key;
    private final ModelChoice choice;
    private final ModelAccess models;
    private final BuiltInJournal journal;
    private final EvaluateLock.Held held;

    BuiltInRun(Run run, ApiKey key, ModelAccess models, BuiltInJournal journal, EvaluateLock.Held held) {
        this.runId = Objects.requireNonNull(run.id(), "stored run has no id");
        this.provider = run.builtIn().orElseThrow().provider();
        this.choice = run.builtIn().orElseThrow().choice();
        this.key = key;
        this.models = models;
        this.journal = journal;
        this.held = held;
    }

    @Override
    public void run() {
        try {
            evaluate();
        } catch (ProviderException e) {
            journal.end(runId, reasonOf(e.failure()), e.getMessage());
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
        Set<String> offered = models.keyModels().refreshModels(provider, key).stream()
                .map(OfferedModel::id)
                .collect(Collectors.toUnmodifiableSet());
        ChosenModels chosen = switch (choice) {
            case ModelChoice.Auto auto -> byTier(auto, offered, models.tables());
            case ModelChoice.Manual manual -> byHand(manual, offered);
        };
        if (chosen == null) {
            return;
        }
        Run run = journal.change(runId, found -> found.chooseModels(chosen));
        journal.end(runId, run.builtIn().orElseThrow().stopRequested() ? StopReason.STOPPED : StopReason.DONE, null);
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
        return new ChosenModels(small.model(), large.model(), small.fallback(), large.fallback());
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
        return new ChosenModels(manual.smallModel(), manual.largeModel(), false, false);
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
        };
    }
}
