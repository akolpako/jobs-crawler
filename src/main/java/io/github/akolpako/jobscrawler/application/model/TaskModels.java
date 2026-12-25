package io.github.akolpako.jobscrawler.application.model;

import io.github.akolpako.jobscrawler.application.port.out.evaluation.ModelTarget;
import io.github.akolpako.jobscrawler.application.port.out.model.CallCancel;
import io.github.akolpako.jobscrawler.application.port.out.model.ModelTables;
import io.github.akolpako.jobscrawler.domain.model.AiSettings;
import io.github.akolpako.jobscrawler.domain.model.AiTask;
import io.github.akolpako.jobscrawler.domain.model.Effort;
import io.github.akolpako.jobscrawler.domain.model.KnownModel;
import io.github.akolpako.jobscrawler.domain.model.ModelLimits;
import io.github.akolpako.jobscrawler.domain.model.ModelRef;
import io.github.akolpako.jobscrawler.domain.model.ModelTier;
import io.github.akolpako.jobscrawler.domain.model.ProviderAccess;
import io.github.akolpako.jobscrawler.domain.model.RoleChoice;
import io.github.akolpako.jobscrawler.domain.model.TaskChoice;
import io.github.akolpako.jobscrawler.domain.model.TaskProblem;
import io.github.akolpako.jobscrawler.domain.model.TierChoice;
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

    /** The model the settings give the task, or why it has none. */
    public TaskModel resolve(AiTask task, AiSettings settings, ModelLists lists) {
        TaskModel found = switch (settings.choice(task)) {
            case TaskChoice.Unset _ ->
                new TaskModel.Blocked(task, TaskProblem.NO_CHOICE, "No model is chosen for the task " + keyOf(task));
            case TaskChoice.Off _ -> new TaskModel.Off(task);
            case TaskChoice.Preset preset -> byTier(task, preset.tier(), lists);
            case TaskChoice.Fixed fixed -> byHand(task, fixed, lists);
        };
        if (found instanceof TaskModel.Ready ready && task.needsWebSearch() && !lists.searchesWeb(ready.model())) {
            return new TaskModel.Blocked(
                    task,
                    TaskProblem.NO_WEB_SEARCH,
                    "Model " + ready.model().model() + " of "
                            + ready.model().provider().display() + " has no web search");
        }
        return found;
    }

    /** The model a tier gives the task now; {@code null} when the key may use none of its list. */
    public @Nullable RoleChoice preset(AiTask task, ModelTier tier, ModelLists lists) {
        List<String> preferred = tables.table(TaskChoice.PRESET_PROVIDER)
                .map(table -> table.tier(tier).of(task))
                .orElseGet(List::of);
        for (String id : preferred) {
            ModelRef model = new ModelRef(TaskChoice.PRESET_PROVIDER, id);
            if (lists.offers(model) && known(model).isPresent()) {
                return new RoleChoice(id, preferred.getFirst());
            }
        }
        return null;
    }

    /** What the server knows of the model; empty for one only the user knows, which has no price. */
    public Optional<KnownModel> known(ModelRef model) {
        return tables.table(model.provider()).flatMap(table -> table.find(model.model()));
    }

    /** What a client that knows two models shows of a tier: the model of the hard rules and the one of the rating. */
    public TierChoice tier(ModelTier tier, ModelLists lists) {
        return new TierChoice(tier, preset(AiTask.HARD_RULES, tier, lists), preset(AiTask.RATING, tier, lists));
    }

    /** Whether a run with these limits can count the model against its limit by money; one without a limit needs no price. */
    public boolean keepsTo(ModelLimits limits, ModelRef model) {
        return limits.costUsd().signum() == 0 || known(model).isPresent();
    }

    /** The levels the model can work at: those of the table, or what the provider says of a model it does not have. */
    public List<Effort> efforts(ModelRef model, ModelLists lists) {
        return known(model).map(KnownModel::efforts).orElseGet(() -> lists.efforts(model));
    }

    /** The level the model works at when a request names none; {@code null} when the server knows no levels of it. */
    public @Nullable Effort defaultEffort(ModelRef model) {
        return known(model).map(KnownModel::defaultEffort).orElse(null);
    }

    /**
     * Where a call of the task goes. A model the table does not know is one the user chose by hand; it is made to
     * call the tool of its answer.
     *
     * @param cancel whether the caller gave the call up while it waits to be sent again
     */
    public ModelTarget target(TaskModel.Ready task, ProviderAccess access, CallCancel cancel) {
        ModelRef model = task.model();
        Optional<KnownModel> known = known(model);
        return new ModelTarget(
                model.provider(),
                access,
                model.model(),
                task.effort(),
                known.map(KnownModel::forcedToolChoice).orElse(true),
                known.map(KnownModel::ratingForcedToolChoice).orElse(true),
                cancel);
    }

    private TaskModel byTier(AiTask task, ModelTier tier, ModelLists lists) {
        RoleChoice role = preset(task, tier, lists);
        if (role == null) {
            return new TaskModel.Blocked(
                    task,
                    TaskProblem.MODEL_UNAVAILABLE,
                    "No model of the tier " + tier.name().toLowerCase(Locale.ROOT) + " is available to the key of "
                            + TaskChoice.PRESET_PROVIDER.display());
        }
        ModelRef model = new ModelRef(TaskChoice.PRESET_PROVIDER, role.model());
        return new TaskModel.Ready(task, model, defaultEffort(model), role.fallback() ? role.preferred() : null);
    }

    private static TaskModel byHand(AiTask task, TaskChoice.Fixed fixed, ModelLists lists) {
        ModelRef model = fixed.model();
        if (!lists.offers(model)) {
            return new TaskModel.Blocked(
                    task,
                    TaskProblem.MODEL_UNAVAILABLE,
                    "Model " + model.model() + " is not available to the key of "
                            + model.provider().display());
        }
        return new TaskModel.Ready(task, model, fixed.effort(), null);
    }

    private static String keyOf(AiTask task) {
        return task.name().toLowerCase(Locale.ROOT);
    }
}
