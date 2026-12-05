package io.github.akolpako.jobscrawler.application.port.in.model;

import io.github.akolpako.jobscrawler.domain.model.KeyCheck;
import io.github.akolpako.jobscrawler.domain.model.ModelKey;
import io.github.akolpako.jobscrawler.domain.model.ProviderKind;
import java.time.Instant;
import java.util.Objects;
import org.jspecify.annotations.Nullable;

/**
 * What a client may know of a stored key: never the key, only its last characters.
 *
 * @param check {@code null} until the server asks the provider about the key
 */
public record KeySummary(
        ProviderKind provider,
        String hint,
        Instant savedAt,
        @Nullable KeyCheck check) {

    public KeySummary {
        Objects.requireNonNull(provider, "provider");
        Objects.requireNonNull(hint, "hint");
        Objects.requireNonNull(savedAt, "savedAt");
    }

    public static KeySummary of(ModelKey key) {
        return new KeySummary(key.provider(), key.key().hint(), key.savedAt(), key.check());
    }
}
