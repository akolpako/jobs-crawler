package io.github.akolpako.jobscrawler.adapter.in.rest.model;

import io.github.akolpako.jobscrawler.adapter.in.rest.shared.ApiKeys;
import io.github.akolpako.jobscrawler.adapter.in.rest.shared.KeysOf;
import io.github.akolpako.jobscrawler.application.port.in.model.KeySummary;
import io.github.akolpako.jobscrawler.application.port.in.model.ProviderOption;
import io.github.akolpako.jobscrawler.domain.model.KeyCheck;
import io.github.akolpako.jobscrawler.domain.model.KeyCheckOutcome;
import io.github.akolpako.jobscrawler.domain.model.ProviderKind;
import java.time.Instant;
import java.util.List;
import org.jspecify.annotations.Nullable;

/**
 * One provider and the models to choose from.
 *
 * @param set          whether a key is stored
 * @param hint         the last 4 characters of the key; {@code null} without a key
 * @param savedAt      {@code null} without a key
 * @param checkOutcome {@code null} until the server asks the provider about the key
 * @param models       what the last accepted check of the key listed; before one, what the server knows
 */
record ProviderOptionBody(
        @KeysOf(ProviderKind.class) String provider,
        boolean set,
        @Nullable String hint,
        @Nullable Instant savedAt,
        @KeysOf(KeyCheckOutcome.class) @Nullable String checkOutcome,
        boolean webSearch,
        List<ModelOptionBody> models) {

    static ProviderOptionBody from(ProviderOption option) {
        KeySummary key = option.key();
        KeyCheck check = key == null ? null : key.check();
        return new ProviderOptionBody(
                ApiKeys.of(option.provider()),
                key != null,
                key == null ? null : key.hint(),
                key == null ? null : key.savedAt(),
                check == null ? null : ApiKeys.of(check.outcome()),
                option.webSearch(),
                option.models().stream().map(ModelOptionBody::from).toList());
    }
}
