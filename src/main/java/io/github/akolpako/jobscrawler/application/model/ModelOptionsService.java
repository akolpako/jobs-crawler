package io.github.akolpako.jobscrawler.application.model;

import io.github.akolpako.jobscrawler.application.port.in.model.KeySummary;
import io.github.akolpako.jobscrawler.application.port.in.model.ModelOption;
import io.github.akolpako.jobscrawler.application.port.in.model.ModelOptions;
import io.github.akolpako.jobscrawler.application.port.in.model.ModelOptionsQuery;
import io.github.akolpako.jobscrawler.application.port.in.model.PresetOption;
import io.github.akolpako.jobscrawler.application.port.in.model.Pricing;
import io.github.akolpako.jobscrawler.application.port.in.model.ProviderOption;
import io.github.akolpako.jobscrawler.application.port.in.model.ProviderState;
import io.github.akolpako.jobscrawler.application.port.out.evaluation.EvaluationModel;
import io.github.akolpako.jobscrawler.application.port.out.model.AgentActivity;
import io.github.akolpako.jobscrawler.application.port.out.model.ModelTables;
import io.github.akolpako.jobscrawler.application.port.out.model.ProviderAccessRepository;
import io.github.akolpako.jobscrawler.domain.model.AiTask;
import io.github.akolpako.jobscrawler.domain.model.KeyCheck;
import io.github.akolpako.jobscrawler.domain.model.KeyCheckOutcome;
import io.github.akolpako.jobscrawler.domain.model.KnownModel;
import io.github.akolpako.jobscrawler.domain.model.ModelKey;
import io.github.akolpako.jobscrawler.domain.model.ModelTable;
import io.github.akolpako.jobscrawler.domain.model.ModelTier;
import io.github.akolpako.jobscrawler.domain.model.OfferedModel;
import io.github.akolpako.jobscrawler.domain.model.OfferedModels;
import io.github.akolpako.jobscrawler.domain.model.ProviderKind;
import io.github.akolpako.jobscrawler.domain.model.RoleChoice;
import io.github.akolpako.jobscrawler.domain.model.TaskChoice;
import java.time.LocalDate;
import java.util.Arrays;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.stream.Collectors;

/** Counts what the form of the plan offers from the tables and the models of the last accepted checks. */
public class ModelOptionsService implements ModelOptionsQuery {

    private final ProviderAccessRepository keys;
    private final ModelTables tables;
    private final EvaluationModel providers;
    private final AgentActivity activity;

    public ModelOptionsService(
            ProviderAccessRepository keys, ModelTables tables, EvaluationModel providers, AgentActivity activity) {
        this.activity = activity;
        this.keys = keys;
        this.tables = tables;
        this.providers = providers;
    }

    @Override
    public ModelOptions options() {
        return new ModelOptions(
                Arrays.stream(AiTask.values()).map(TaskEstimates::option).toList(),
                Arrays.stream(ProviderKind.values()).map(this::provider).toList(),
                Arrays.stream(ModelTier.values()).map(this::preset).toList(),
                tables.table(TaskChoice.PRESET_PROVIDER).orElseThrow().profile().vacancies(),
                tables.providers().stream()
                        .flatMap(provider -> tables.table(provider).stream())
                        .map(ModelTable::pricesAsOf)
                        .min(LocalDate::compareTo)
                        .orElseThrow(),
                activity.lastUse().orElse(null));
    }

    /** The provider as the options show it now. */
    ProviderOption provider(ProviderKind provider) {
        boolean webSearch = providers.searchesWeb(provider);
        ModelKey key = keys.find(provider).orElse(null);
        if (key == null) {
            return keys.findUnreadable(provider)
                    .map(lost -> new ProviderOption(
                            provider,
                            ProviderState.UNREADABLE,
                            new KeySummary(provider, lost.hint(), lost.savedAt(), null),
                            null,
                            webSearch,
                            knownModels(provider),
                            names(provider)))
                    .orElseGet(() -> new ProviderOption(
                            provider,
                            ProviderState.MISSING,
                            null,
                            null,
                            webSearch,
                            knownModels(provider),
                            names(provider)));
        }
        OfferedModels offered = key.offered();
        return new ProviderOption(
                provider,
                stateOf(key),
                KeySummary.of(key),
                offered == null ? null : offered.checkedAt(),
                webSearch,
                offered == null
                        ? knownModels(provider)
                        : offered.models().stream()
                                .map(model -> offered(provider, model))
                                .toList(),
                names(provider));
    }

    // The models of an accepted key outlive a check that found the provider out of reach, and so does the state.
    private static ProviderState stateOf(ModelKey key) {
        KeyCheck check = key.check();
        if (check != null && check.outcome() == KeyCheckOutcome.REJECTED) {
            return ProviderState.REJECTED;
        }
        return key.offered() == null ? ProviderState.UNCHECKED : ProviderState.ACCEPTED;
    }

    private List<ModelOption> knownModels(ProviderKind provider) {
        return tables.table(provider).stream()
                .flatMap(table -> table.models().stream().map(model -> known(table, model)))
                .toList();
    }

    private Map<String, String> names(ProviderKind provider) {
        return tables.table(provider).stream()
                .flatMap(table -> table.models().stream())
                .collect(Collectors.toMap(KnownModel::id, KnownModel::name));
    }

    private ModelOption offered(ProviderKind provider, OfferedModel model) {
        return tables.table(provider)
                .flatMap(table -> table.find(model.id()).map(found -> known(table, found)))
                .map(known -> new ModelOption(
                        known.id(),
                        // A provider that names no model gives its id for the name.
                        model.name().equals(model.id()) ? known.name() : model.name(),
                        known.efforts(),
                        known.defaultEffort(),
                        model.webSearch(),
                        known.pricing(),
                        known.costs()))
                .orElseGet(() -> new ModelOption(
                        model.id(), model.name(), model.efforts(), null, model.webSearch(), Pricing.UNKNOWN, Map.of()));
    }

    private static ModelOption known(ModelTable table, KnownModel model) {
        return new ModelOption(
                model.id(),
                model.name(),
                model.efforts(),
                model.defaultEffort(),
                null,
                Pricing.KNOWN,
                TaskEstimates.costs(table, model));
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
