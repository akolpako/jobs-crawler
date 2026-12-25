package io.github.akolpako.jobscrawler.application.port.in.model;

import io.github.akolpako.jobscrawler.domain.model.ProviderKind;
import java.util.List;
import java.util.Objects;
import org.jspecify.annotations.Nullable;

/**
 * One provider and the models to choose from.
 *
 * @param key       {@code null} when the provider is not set up
 * @param webSearch whether the provider has a web search at all
 * @param models    what the last accepted check of the key listed; before one, what the server knows
 */
public record ProviderOption(
        ProviderKind provider, @Nullable KeySummary key, boolean webSearch, List<ModelOption> models) {

    public ProviderOption {
        Objects.requireNonNull(provider, "provider");
        models = List.copyOf(models);
    }
}
