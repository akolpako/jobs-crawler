package io.github.akolpako.jobscrawler.adapter.in.rest.model;

import io.github.akolpako.jobscrawler.adapter.in.rest.shared.ApiKeys;
import io.github.akolpako.jobscrawler.adapter.in.rest.shared.KeysOf;
import io.github.akolpako.jobscrawler.application.port.in.model.KeySummary;
import io.github.akolpako.jobscrawler.application.port.in.model.ProviderOption;
import io.github.akolpako.jobscrawler.application.port.in.model.ProviderState;
import io.github.akolpako.jobscrawler.domain.model.KeyCheck;
import io.github.akolpako.jobscrawler.domain.model.KeyCheckOutcome;
import io.github.akolpako.jobscrawler.domain.model.ProviderKind;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import org.jspecify.annotations.Nullable;

/**
 * One provider and the models to choose from.
 *
 * @param name         the name of the service, the same in every language
 * @param state        a key that is {@code unreadable} was stored before the master key was lost and counts as missing
 * @param hint         the last 4 characters of the key; {@code null} without a key
 * @param savedAt      {@code null} without a key
 * @param checkedAt    {@code null} until the server asks the provider about the key
 * @param checkOutcome of the last check: an {@code accepted} provider may have been {@code unreachable} since
 * @param modelsAsOf   when the provider last listed {@code models}: a model that is not among them is no longer offered;
 *                     {@code null} when the list is only what the server knows
 * @param modelNames   the names of the models the server knows, by id, to show a model that {@code models} lacks
 * @param models       what the last accepted check of the key listed; before one, what the server knows
 */
record ProviderOptionBody(
        @KeysOf(ProviderKind.class) String provider,
        String name,
        @KeysOf(ProviderState.class) String state,
        @Nullable String hint,
        @Nullable Instant savedAt,
        @Nullable Instant checkedAt,
        @KeysOf(KeyCheckOutcome.class) @Nullable String checkOutcome,
        @Nullable Instant modelsAsOf,
        boolean webSearch,
        List<ModelOptionBody> models,
        Map<String, String> modelNames) {

    static ProviderOptionBody from(ProviderOption option) {
        KeySummary key = option.key();
        KeyCheck check = key == null ? null : key.check();
        return new ProviderOptionBody(
                ApiKeys.of(option.provider()),
                option.provider().display(),
                ApiKeys.of(option.state()),
                key == null ? null : key.hint(),
                key == null ? null : key.savedAt(),
                check == null ? null : check.at(),
                check == null ? null : ApiKeys.of(check.outcome()),
                option.modelsAsOf(),
                option.webSearch(),
                option.models().stream().map(ModelOptionBody::from).toList(),
                new TreeMap<>(option.names()));
    }
}
