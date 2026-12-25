package io.github.akolpako.jobscrawler.adapter.out.model;

import io.github.akolpako.jobscrawler.application.port.out.model.ModelTables;
import io.github.akolpako.jobscrawler.domain.model.CostProfile;
import io.github.akolpako.jobscrawler.domain.model.KnownModel;
import io.github.akolpako.jobscrawler.domain.model.LongPrompt;
import io.github.akolpako.jobscrawler.domain.model.ModelTable;
import io.github.akolpako.jobscrawler.domain.model.ModelTier;
import io.github.akolpako.jobscrawler.domain.model.ProviderKind;
import io.github.akolpako.jobscrawler.domain.model.TierModels;
import io.github.akolpako.jobscrawler.domain.model.TokenPrice;
import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.math.BigDecimal;
import java.net.URI;
import java.time.LocalDate;
import java.util.Arrays;
import java.util.EnumMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.jspecify.annotations.Nullable;
import org.springframework.core.io.ClassPathResource;
import org.springframework.stereotype.Component;
import tools.jackson.databind.json.JsonMapper;

/**
 * Reads the table of each provider from {@code classpath:model/<provider>.json} once, at start: a broken table is a
 * fault of the build, so the server does not start with it.
 */
@Component
public class ModelTableResources implements ModelTables {

    private final Map<ProviderKind, ModelTable> tables;

    public ModelTableResources(JsonMapper json) {
        this.tables = Arrays.stream(ProviderKind.values())
                .map(provider -> read(json, provider))
                .flatMap(Optional::stream)
                .collect(Collectors.toUnmodifiableMap(ModelTable::provider, Function.identity()));
    }

    @Override
    public Optional<ModelTable> table(ProviderKind provider) {
        return Optional.ofNullable(tables.get(provider));
    }

    @Override
    public Set<ProviderKind> providers() {
        return tables.keySet();
    }

    private static Optional<ModelTable> read(JsonMapper json, ProviderKind provider) {
        ClassPathResource resource = new ClassPathResource("model/" + provider.key() + ".json");
        if (!resource.exists()) {
            return Optional.empty();
        }
        try (InputStream in = resource.getInputStream()) {
            return Optional.of(json.readValue(in, TableFile.class).toDomain(provider));
        } catch (IOException e) {
            throw new UncheckedIOException("Cannot read the table of " + provider.key(), e);
        }
    }

    private record TableFile(
            String provider,
            LocalDate pricesAsOf,
            URI pricesUrl,
            BigDecimal webSearchPer1000,
            List<ModelEntry> models,
            Map<String, TierEntry> tiers,
            Map<String, String> ignored,
            CostProfile profile) {

        ModelTable toDomain(ProviderKind expected) {
            if (!expected.key().equals(provider)) {
                throw new IllegalStateException("The table of " + expected.key() + " names " + provider);
            }
            Map<ModelTier, TierModels> byTier = new EnumMap<>(ModelTier.class);
            tiers.forEach((tier, entry) -> byTier.put(
                    ModelTier.valueOf(tier.toUpperCase(Locale.ROOT)), new TierModels(entry.small(), entry.large())));
            return new ModelTable(
                    expected,
                    pricesAsOf,
                    pricesUrl,
                    webSearchPer1000,
                    models.stream().map(ModelEntry::toDomain).toList(),
                    byTier,
                    ignored,
                    profile);
        }
    }

    /** @param ratingForcedToolChoice {@code null} when the model rates the way it answers every other call */
    private record ModelEntry(
            String id,
            String name,
            String line,
            TokenPrice price,
            @Nullable LongPrompt longPrompt,
            boolean forcedToolChoice,
            @Nullable Boolean ratingForcedToolChoice) {

        KnownModel toDomain() {
            Boolean rating = ratingForcedToolChoice;
            return new KnownModel(
                    id, name, line, price, longPrompt, forcedToolChoice, rating == null ? forcedToolChoice : rating);
        }
    }

    private record TierEntry(List<String> small, List<String> large) {}
}
