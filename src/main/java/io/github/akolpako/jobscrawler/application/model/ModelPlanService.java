package io.github.akolpako.jobscrawler.application.model;

import io.github.akolpako.jobscrawler.application.port.in.model.ConfigurePlanUseCase;
import io.github.akolpako.jobscrawler.application.port.out.evaluation.EvaluationModel;
import io.github.akolpako.jobscrawler.application.port.out.model.ModelSettingsRepository;
import io.github.akolpako.jobscrawler.application.port.out.model.ModelTables;
import io.github.akolpako.jobscrawler.application.port.out.model.ProviderAccessRepository;
import io.github.akolpako.jobscrawler.domain.model.AiSettings;
import io.github.akolpako.jobscrawler.domain.model.AiTask;
import io.github.akolpako.jobscrawler.domain.model.AiTaskName;
import io.github.akolpako.jobscrawler.domain.model.Effort;
import io.github.akolpako.jobscrawler.domain.model.ModelKey;
import io.github.akolpako.jobscrawler.domain.model.ModelRef;
import io.github.akolpako.jobscrawler.domain.model.ModelRefusal;
import io.github.akolpako.jobscrawler.domain.model.OfferedModels;
import io.github.akolpako.jobscrawler.domain.model.ProviderKind;
import io.github.akolpako.jobscrawler.domain.model.TaskChoice;
import io.github.akolpako.jobscrawler.domain.shared.InvalidValueException;
import java.util.Arrays;
import java.util.EnumMap;
import java.util.Locale;
import java.util.Map;
import java.util.stream.Stream;

/** Reads and saves the plan, and refuses a choice that could not work. */
public class ModelPlanService implements ConfigurePlanUseCase {

    private final ModelSettingsRepository settings;
    private final ProviderAccessRepository keys;
    private final ModelTables tables;
    private final EvaluationModel providers;

    public ModelPlanService(
            ModelSettingsRepository settings,
            ProviderAccessRepository keys,
            ModelTables tables,
            EvaluationModel providers) {
        this.settings = settings;
        this.keys = keys;
        this.tables = tables;
        this.providers = providers;
    }

    @Override
    public AiSettings plan() {
        return settings.find().orElseGet(() -> UnsavedPlan.of(keys));
    }

    @Override
    public AiSettings savePlan(AiSettings plan) {
        AiSettings stored = plan();
        Map<AiTask, TaskChoice> checked = new EnumMap<>(AiTask.class);
        plan.tasks()
                .forEach((task, choice) ->
                        checked.put(task, choice.equals(stored.choice(task)) ? choice : checked(task, choice)));
        return settings.save(plan.withTasks(checked));
    }

    private TaskChoice checked(AiTask task, TaskChoice choice) {
        return switch (choice) {
            case TaskChoice.Unset unset -> unset;
            case TaskChoice.Off off -> off;
            case TaskChoice.Preset preset -> {
                requireKey(task, TaskChoice.PRESET_PROVIDER);
                yield preset;
            }
            case TaskChoice.Fixed fixed -> checked(task, fixed);
        };
    }

    private TaskChoice checked(AiTask task, TaskChoice.Fixed fixed) {
        ModelRef model = fixed.model();
        ProviderKind provider = model.provider();
        OfferedModels offered = requireKey(task, provider).offered();
        ModelLists lists = offered == null
                ? ModelLists.NOT_ASKED
                : ModelLists.of(provider, offered.models(), providers.searchesWeb(provider));
        if (!lists.offers(model)) {
            throw refused(ModelRefusal.TASK_MODEL_UNAVAILABLE, task, model.model(), provider.display());
        }
        if (task.needsWebSearch() && !lists.searchesWeb(model)) {
            throw refused(ModelRefusal.NO_WEB_SEARCH, task, model.model(), provider.display());
        }
        TaskModels models = new TaskModels(tables);
        Effort effort = fixed.effort();
        if (effort == null) {
            return new TaskChoice.Fixed(model, models.defaultEffort(model));
        }
        if (!models.efforts(model, lists).contains(effort)) {
            throw refused(
                    ModelRefusal.EFFORT_UNSUPPORTED,
                    task,
                    model.model(),
                    effort.name().toLowerCase(Locale.ROOT));
        }
        return fixed;
    }

    private ModelKey requireKey(AiTask task, ProviderKind provider) {
        return keys.find(provider).orElseThrow(() -> refused(ModelRefusal.PROVIDER_MISSING, task, provider.display()));
    }

    private static InvalidValueException refused(ModelRefusal refusal, AiTask task, String... values) {
        return new InvalidValueException(
                refusal.with(Stream.concat(Stream.of(AiTaskName.of(task)), Arrays.stream(values))
                        .toArray()));
    }
}
