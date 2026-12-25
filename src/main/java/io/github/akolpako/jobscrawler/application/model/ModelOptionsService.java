package io.github.akolpako.jobscrawler.application.model;

import io.github.akolpako.jobscrawler.application.port.in.model.KeySummary;
import io.github.akolpako.jobscrawler.application.port.in.model.ModelOption;
import io.github.akolpako.jobscrawler.application.port.in.model.ModelOptions;
import io.github.akolpako.jobscrawler.application.port.in.model.ModelOptionsQuery;
import io.github.akolpako.jobscrawler.application.port.in.model.PresetOption;
import io.github.akolpako.jobscrawler.application.port.in.model.ProviderOption;
import io.github.akolpako.jobscrawler.application.port.out.evaluation.EvaluationModel;
import io.github.akolpako.jobscrawler.application.port.out.model.AgentActivity;
import io.github.akolpako.jobscrawler.application.port.out.model.ModelKeyRepository;
import io.github.akolpako.jobscrawler.application.port.out.model.ModelTables;
import io.github.akolpako.jobscrawler.domain.model.AiTask;
import io.github.akolpako.jobscrawler.domain.model.KnownModel;
import io.github.akolpako.jobscrawler.domain.model.ModelKey;
import io.github.akolpako.jobscrawler.domain.model.ModelTable;
import io.github.akolpako.jobscrawler.domain.model.ModelTier;
import io.github.akolpako.jobscrawler.domain.model.OfferedModel;
import io.github.akolpako.jobscrawler.domain.model.OfferedModels;
import io.github.akolpako.jobscrawler.domain.model.ProviderKind;
import io.github.akolpako.jobscrawler.domain.model.RoleChoice;
import io.github.akolpako.jobscrawler.domain.model.StepCosts;
import io.github.akolpako.jobscrawler.domain.model.TaskChoice;
import java.time.LocalDate;
import java.util.Arrays;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/** Counts what the form of the plan offers from the tables and the models of the last accepted checks. */
public class ModelOptionsService implements ModelOptionsQuery {

    private final ModelKeyRepository keys;
    private final ModelTables tables;
    private final EvaluationModel providers;

    private final AgentActivity activity;

    public ModelOptionsService(
            ModelKeyRepository keys, ModelTables tables, EvaluationModel providers, AgentActivity activity) {
        this.activity = activity;
        this.keys = keys;
        this.tables = tables;
        this.providers = providers;
    }

    @Override
    public ModelOptions options() {
        return new ModelOptions(
                Arrays.stream(ProviderKind.values()).map(this::provider).toList(),
                Arrays.stream(ModelTier.values()).map(this::preset).toList(),
                tables.providers().stream()
                        .flatMap(provider -> tables.table(provider).stream())
                        .map(ModelTable::pricesAsOf)
                        .min(LocalDate::compareTo)
                        .orElseThrow(),
                activity.lastUse().orElse(null));
    }

    private ProviderOption provider(ProviderKind provider) {
        ModelKey key = keys.find(provider).orElse(null);
        OfferedModels offered = key == null ? null : key.offered();
        List<ModelOption> models = offered == null
                ? tables.table(provider).stream()
                        .flatMap(table -> table.models().stream().map(model -> known(table, model)))
                        .toList()
                : offered.models().stream()
                        .map(model -> offered(provider, model))
                        .toList();
        return new ProviderOption(
                provider, key == null ? null : KeySummary.of(key), providers.searchesWeb(provider), models);
    }

    private ModelOption offered(ProviderKind provider, OfferedModel model) {
        return tables.table(provider)
                .flatMap(table -> table.find(model.id()).map(found -> known(table, found)))
                .map(known -> new ModelOption(
                        known.id(),
                        model.name(),
                        known.efforts(),
                        known.defaultEffort(),
                        model.webSearch(),
                        true,
                        known.costs()))
                .orElseGet(() -> new ModelOption(
                        model.id(), model.name(), model.efforts(), null, model.webSearch(), false, Map.of()));
    }

    private static ModelOption known(ModelTable table, KnownModel model) {
        StepCosts costs = table.costs(model);
        return new ModelOption(
                model.id(),
                model.name(),
                model.efforts(),
                model.defaultEffort(),
                null,
                true,
                Map.of(
                        AiTask.HARD_RULES,
                        costs.filter(),
                        AiTask.RATING,
                        costs.rating(),
                        AiTask.COMPANY_BRIEFS,
                        costs.briefs(),
                        AiTask.TRANSLATION,
                        costs.translation()));
    }

    private PresetOption preset(ModelTier tier) {
        ProviderKind provider = TaskChoice.PRESET_PROVIDER;
        ModelLists lists = keys.find(provider)
                .flatMap(key -> Optional.ofNullable(key.offered()))
                .map(offered -> ModelLists.of(provider, offered.models(), providers.searchesWeb(provider)))
                .orElse(ModelLists.NOT_ASKED);
        TaskModels models = new TaskModels(tables);
        Map<AiTask, RoleChoice> given = new EnumMap<>(AiTask.class);
        for (AiTask task : AiTask.values()) {
            RoleChoice choice = models.preset(task, tier, lists);
            if (choice != null) {
                given.put(task, choice);
            }
        }
        return new PresetOption(tier, given);
    }
}
