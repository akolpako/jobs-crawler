package io.github.akolpako.jobscrawler.adapter.in.rest.model;

import io.github.akolpako.jobscrawler.adapter.in.rest.shared.ApiKeys;
import io.github.akolpako.jobscrawler.adapter.in.rest.shared.KeysOf;
import io.github.akolpako.jobscrawler.application.port.in.model.KeySummary;
import io.github.akolpako.jobscrawler.domain.model.KeyCheck;
import io.github.akolpako.jobscrawler.domain.model.KeyCheckOutcome;
import io.github.akolpako.jobscrawler.domain.model.ProviderKind;
import java.time.Instant;
import org.jspecify.annotations.Nullable;

/**
 * What the client may know of the key of the provider; never the key itself.
 *
 * @param set          whether a key is stored
 * @param hint         the last 4 characters of the key; {@code null} without a key
 * @param savedAt      {@code null} without a key
 * @param checkedAt    {@code null} until the server asks the provider about the key
 * @param checkOutcome {@code null} until the server asks the provider about the key
 */
record ModelKeyBody(
        @KeysOf(ProviderKind.class) String provider,
        boolean set,
        @Nullable String hint,
        @Nullable Instant savedAt,
        @Nullable Instant checkedAt,
        @KeysOf(KeyCheckOutcome.class) @Nullable String checkOutcome) {

    static ModelKeyBody none(ProviderKind provider) {
        return new ModelKeyBody(ApiKeys.of(provider), false, null, null, null, null);
    }

    static ModelKeyBody from(KeySummary key) {
        KeyCheck check = key.check();
        return new ModelKeyBody(
                ApiKeys.of(key.provider()),
                true,
                key.hint(),
                key.savedAt(),
                check == null ? null : check.at(),
                check == null ? null : ApiKeys.of(check.outcome()));
    }
}
