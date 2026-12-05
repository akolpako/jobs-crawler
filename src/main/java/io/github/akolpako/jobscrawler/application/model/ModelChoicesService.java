package io.github.akolpako.jobscrawler.application.model;

import io.github.akolpako.jobscrawler.application.port.in.model.ChoosableModel;
import io.github.akolpako.jobscrawler.application.port.in.model.ConfigureModelUseCase;
import io.github.akolpako.jobscrawler.application.port.in.model.ModelChoices;
import io.github.akolpako.jobscrawler.application.port.in.model.ModelChoicesQuery;
import io.github.akolpako.jobscrawler.application.port.out.model.ModelKeyRepository;
import io.github.akolpako.jobscrawler.application.port.out.model.ModelTables;
import io.github.akolpako.jobscrawler.domain.model.KnownModel;
import io.github.akolpako.jobscrawler.domain.model.ModelChooser;
import io.github.akolpako.jobscrawler.domain.model.ModelKey;
import io.github.akolpako.jobscrawler.domain.model.ModelTable;
import io.github.akolpako.jobscrawler.domain.model.ModelTier;
import io.github.akolpako.jobscrawler.domain.model.OfferedModel;
import io.github.akolpako.jobscrawler.domain.model.OfferedModels;
import io.github.akolpako.jobscrawler.domain.model.ProviderKind;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;
import org.jspecify.annotations.Nullable;

/**
 * Counts what each tier and each model gives from the table and the models of the last accepted check. Before such a
 * check every model of the table counts as available, so the tiers show their first models as expected.
 */
public class ModelChoicesService implements ModelChoicesQuery {

    private final ConfigureModelUseCase settings;
    private final ModelKeyRepository keys;
    private final ModelTables tables;

    public ModelChoicesService(ConfigureModelUseCase settings, ModelKeyRepository keys, ModelTables tables) {
        this.settings = settings;
        this.keys = keys;
        this.tables = tables;
    }

    @Override
    public ModelChoices choices() {
        ProviderKind provider = settings.settings().provider();
        OfferedModels offered = keys.find(provider).map(ModelKey::offered).orElse(null);
        List<OfferedModel> models = offered == null ? List.of() : offered.models();
        Optional<ModelTable> found = tables.table(provider);
        if (found.isEmpty()) {
            return new ModelChoices(
                    provider,
                    false,
                    offered == null ? null : offered.checkedAt(),
                    null,
                    null,
                    List.of(),
                    models.stream().map(ModelChoicesService::unknown).toList());
        }
        ModelTable table = found.get();
        Set<String> available = offered == null
                ? table.models().stream().map(KnownModel::id).collect(Collectors.toSet())
                : models.stream().map(OfferedModel::id).collect(Collectors.toSet());
        return new ModelChoices(
                provider,
                !table.tiers().isEmpty(),
                offered == null ? null : offered.checkedAt(),
                table.pricesAsOf(),
                table.profile(),
                Arrays.stream(ModelTier.values())
                        .map(tier -> ModelChooser.choose(tier, table, available))
                        .toList(),
                models(table, offered));
    }

    private static List<ChoosableModel> models(ModelTable table, @Nullable OfferedModels offered) {
        List<ChoosableModel> all = new ArrayList<>();
        for (KnownModel model : table.models()) {
            all.add(known(table, model, offered));
        }
        if (offered != null) {
            offered.models().stream()
                    .filter(model -> table.find(model.id()).isEmpty())
                    .map(ModelChoicesService::unknown)
                    .forEach(all::add);
        }
        return all;
    }

    private static ChoosableModel known(ModelTable table, KnownModel model, @Nullable OfferedModels offered) {
        OfferedModel match = offered == null ? null : find(offered.models(), model.id());
        String line = match == null ? null : match.line();
        return new ChoosableModel(
                model.id(),
                match == null ? model.name() : match.name(),
                line == null ? model.line() : line,
                match == null ? null : match.lifecycle(),
                offered == null ? null : match != null,
                true,
                true,
                match == null ? null : match.webSearch(),
                table.costs(model));
    }

    private static @Nullable OfferedModel find(List<OfferedModel> models, String id) {
        return models.stream()
                .filter(model -> model.id().equals(id))
                .findFirst()
                .orElse(null);
    }

    private static ChoosableModel unknown(OfferedModel model) {
        return new ChoosableModel(
                model.id(), model.name(), model.line(), model.lifecycle(), true, false, false, model.webSearch(), null);
    }
}
