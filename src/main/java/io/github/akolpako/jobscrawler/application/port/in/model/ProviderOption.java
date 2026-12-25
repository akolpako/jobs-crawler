package io.github.akolpako.jobscrawler.application.port.in.model;

import io.github.akolpako.jobscrawler.domain.model.ProviderKind;
import java.time.Instant;
import java.util.List;
import java.util.Objects;
import org.jspecify.annotations.Nullable;

/**
 * One provider and the models to choose from.
 *
 * @param key        {@code null} when nothing is stored; of a key that cannot be read, what is left of it
 * @param modelsAsOf when the provider last listed {@code models}; {@code null} when the list is what the server knows
 * @param webSearch whether the provider has a web search at all
 * @param models    what the last accepted check of the key listed; before one, what the server knows
 */
public record ProviderOption(
        ProviderKind provider,
        ProviderState state,
        @Nullable KeySummary key,
        @Nullable Instant modelsAsOf,
        boolean webSearch,
        List<ModelOption> models) {

    public ProviderOption {
        Objects.requireNonNull(provider, "provider");
        Objects.requireNonNull(state, "state");
        models = List.copyOf(models);
    }
}
