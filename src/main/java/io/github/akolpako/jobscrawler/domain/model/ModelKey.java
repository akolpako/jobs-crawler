package io.github.akolpako.jobscrawler.domain.model;

import java.time.Instant;
import java.util.Objects;
import org.jspecify.annotations.Nullable;

/**
 * The key of a provider as this machine stores it.
 *
 * @param check   {@code null} until the server asks the provider about this key
 * @param version {@code null} before the first save
 */
public record ModelKey(
        ProviderKind provider,
        ApiKey key,
        Instant savedAt,
        @Nullable KeyCheck check,
        @Nullable Long version) {

    public ModelKey {
        Objects.requireNonNull(provider, "provider");
        Objects.requireNonNull(key, "key");
        Objects.requireNonNull(savedAt, "savedAt");
    }

    /** A new key replaces the stored one of {@code version} and drops what was known about it. */
    public static ModelKey replacing(ProviderKind provider, ApiKey key, Instant savedAt, @Nullable Long version) {
        return new ModelKey(provider, key, savedAt, null, version);
    }

    public ModelKey withVersion(@Nullable Long changed) {
        return new ModelKey(provider, key, savedAt, check, changed);
    }
}
