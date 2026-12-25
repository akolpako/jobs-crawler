package io.github.akolpako.jobscrawler.application.model;

import io.github.akolpako.jobscrawler.application.port.out.evaluation.ModelTarget;
import io.github.akolpako.jobscrawler.application.port.out.model.CallCancel;
import io.github.akolpako.jobscrawler.application.port.out.model.ModelTables;
import io.github.akolpako.jobscrawler.domain.model.AiTask;
import io.github.akolpako.jobscrawler.domain.model.ApiKey;
import io.github.akolpako.jobscrawler.domain.model.KnownModel;
import io.github.akolpako.jobscrawler.domain.model.ModelChoice;
import io.github.akolpako.jobscrawler.domain.model.ModelRef;
import io.github.akolpako.jobscrawler.domain.model.ModelTier;
import io.github.akolpako.jobscrawler.domain.model.ProviderKind;
import io.github.akolpako.jobscrawler.domain.model.RoleChoice;
import io.github.akolpako.jobscrawler.domain.model.TaskProblem;
import io.github.akolpako.jobscrawler.domain.model.TierChoice;
import io.github.akolpako.jobscrawler.domain.model.TierModels;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.Optional;
import org.jspecify.annotations.Nullable;

/**
 * Turns the choice of the settings into the model of a task: the only place that picks one. A tier gives a task the
 * first model of its list that the key may use and the table prices. A model the table does not know is never picked by
 * a tier, however new: without a price it could not count against the limit by money.
 */
public record TaskModels(ModelTables tables) {

    public TaskModels {
        Objects.requireNonNull(tables, "tables");
    }

    /** The model {@code choice} gives the task; whether the user wants the task at all is not asked here. */
    public TaskModel resolve(AiTask task, ProviderKind provider, ModelChoice choice, ModelLists lists) {
        TaskModel found = switch (choice) {
            case ModelChoice.Auto auto -> byTier(task, provider, tierOf(task, auto.tier()), lists);
            case ModelChoice.Manual manual -> byHand(task, new ModelRef(provider, chosen(task, manual)), lists);
        };
        if (found instanceof TaskModel.Ready ready && task.needsWebSearch() && !lists.searchesWeb(ready.model())) {
            return new TaskModel.Blocked(
                    task,
                    TaskProblem.NO_WEB_SEARCH,
                    "Model " + ready.model().model() + " of " + provider.display() + " has no web search");
        }
        return found;
    }

    /** The models a tier gives now, as the settings show them. */
    public TierChoice tier(ModelTier tier, ProviderKind provider, ModelLists lists) {
        TierModels models = tables.table(provider)
                .map(table -> table.tier(tier))
                .orElseGet(() -> new TierModels(List.of(), List.of()));
        return new TierChoice(tier, first(models.small(), provider, lists), first(models.large(), provider, lists));
    }

    /** What the server knows of the model; empty for one only the user knows, which has no price. */
    public Optional<KnownModel> known(ModelRef model) {
        return tables.table(model.provider()).flatMap(table -> table.find(model.model()));
    }

    /**
     * Where a call of the model goes. A model the table does not know is one the user chose by hand; it is made to
     * call the tool of its answer.
     *
     * @param cancel whether the caller gave the call up while it waits to be sent again
     */
    public ModelTarget target(ModelRef model, ApiKey key, CallCancel cancel) {
        return known(model)
                .map(known -> new ModelTarget(
                        model.provider(),
                        key,
                        model.model(),
                        known.forcedToolChoice(),
                        known.ratingForcedToolChoice(),
                        cancel))
                .orElseGet(() -> new ModelTarget(model.provider(), key, model.model(), true, cancel));
    }

    private TaskModel byTier(AiTask task, ProviderKind provider, ModelTier tier, ModelLists lists) {
        TierChoice models = tier(tier, provider, lists);
        RoleChoice role = usesLarge(task) ? models.large() : models.small();
        if (role == null) {
            return new TaskModel.Blocked(
                    task,
                    TaskProblem.MODEL_UNAVAILABLE,
                    "No model of the tier " + tier.name().toLowerCase(Locale.ROOT) + " is available to the key of "
                            + provider.display());
        }
        return new TaskModel.Ready(
                task, new ModelRef(provider, role.model()), role.fallback() ? role.preferred() : null);
    }

    private static TaskModel byHand(AiTask task, ModelRef model, ModelLists lists) {
        if (!lists.offers(model)) {
            return new TaskModel.Blocked(
                    task,
                    TaskProblem.MODEL_UNAVAILABLE,
                    "Model " + model.model() + " is not available to the key of "
                            + model.provider().display());
        }
        return new TaskModel.Ready(task, model, null);
    }

    private static String chosen(AiTask task, ModelChoice.Manual manual) {
        return usesLarge(task) ? manual.largeModel() : manual.smallModel();
    }

    private static boolean usesLarge(AiTask task) {
        return switch (task) {
            case CARD_CHECK, HARD_RULES, REJECTION_CHECK, TRANSLATION -> false;
            case COMPANY_BRIEFS, RATING, CV_REVIEW, CV_FIT -> true;
        };
    }

    /** Advice on the CV is one call a user reads word by word, so it takes the tier above. */
    private static ModelTier tierOf(AiTask task, ModelTier tier) {
        return switch (task) {
            case CV_REVIEW, CV_FIT -> tier.stepUp();
            case CARD_CHECK, HARD_RULES, REJECTION_CHECK, COMPANY_BRIEFS, RATING, TRANSLATION -> tier;
        };
    }

    private @Nullable RoleChoice first(List<String> preferred, ProviderKind provider, ModelLists lists) {
        for (String id : preferred) {
            ModelRef model = new ModelRef(provider, id);
            if (lists.offers(model) && known(model).isPresent()) {
                return new RoleChoice(id, preferred.getFirst());
            }
        }
        return null;
    }
}
