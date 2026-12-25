package io.github.akolpako.jobscrawler.domain.model;

import java.util.Objects;

/** What the server needs to call a provider. */
public sealed interface ProviderAccess {

    /** The provider is called at its own address with a key of the user. */
    record Key(ApiKey key) implements ProviderAccess {

        public Key {
            Objects.requireNonNull(key, "key");
        }
    }

    static ProviderAccess of(ApiKey key) {
        return new Key(key);
    }
}
