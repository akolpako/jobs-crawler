package io.github.akolpako.jobscrawler.domain.model;

import java.time.Instant;
import java.util.Objects;

/** A stored key that can no longer be decrypted: what is left of it to tell the user which one to enter again. */
public record UnreadableKey(ProviderKind provider, String hint, Instant savedAt) {

    public UnreadableKey {
        Objects.requireNonNull(provider, "provider");
        Objects.requireNonNull(hint, "hint");
        Objects.requireNonNull(savedAt, "savedAt");
    }
}
