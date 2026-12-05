package io.github.akolpako.jobscrawler.domain.model;

import java.time.Instant;
import java.util.List;
import java.util.Objects;
import org.jspecify.annotations.Nullable;

/**
 * The key of a provider as this machine stores it.
 *
 * @param check   {@code null} until the server asks the provider about this key
 * @param offered the models of the last check the provider accepted; {@code null} before one, and after a later
 *     check it refused, so that no one picks from the models of a key that no longer works
 * @param version {@code null} before the first save
 */
public record ModelKey(
        ProviderKind provider,
        ApiKey key,
        Instant savedAt,
        @Nullable KeyCheck check,
        @Nullable OfferedModels offered,
        @Nullable Long version) {

    public ModelKey {
        Objects.requireNonNull(provider, "provider");
        Objects.requireNonNull(key, "key");
        Objects.requireNonNull(savedAt, "savedAt");
    }

    /** A new key replaces the stored one of {@code version} and drops what was known about it. */
    public static ModelKey replacing(ProviderKind provider, ApiKey key, Instant savedAt, @Nullable Long version) {
        return new ModelKey(provider, key, savedAt, null, null, version);
    }

    /**
     * The key after the provider answered a check: an accepted key keeps the models it was given, a refused one
     * loses those of earlier checks, and a provider out of reach changes nothing but the outcome.
     *
     * @param models what the provider gave; read only when it accepted the key
     */
    public ModelKey checked(KeyCheck check, List<OfferedModel> models) {
        OfferedModels kept = switch (check.outcome()) {
            case ACCEPTED -> new OfferedModels(check.at(), models);
            case REJECTED -> null;
            case UNREACHABLE -> offered;
        };
        return new ModelKey(provider, key, savedAt, check, kept, version);
    }

    public ModelKey withVersion(@Nullable Long changed) {
        return new ModelKey(provider, key, savedAt, check, offered, changed);
    }
}
