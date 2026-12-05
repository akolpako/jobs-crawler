package io.github.akolpako.jobscrawler.application.port.in.model;

import io.github.akolpako.jobscrawler.domain.model.ApiKey;
import io.github.akolpako.jobscrawler.domain.model.ProviderKind;
import java.util.Optional;

/** Keeps the key of the provider of the AI settings. No answer carries the key itself. */
public interface ManageModelKeyUseCase {

    /** The provider of the AI settings, whose key the other calls handle. */
    ProviderKind provider();

    /** Empty while the provider has no key. */
    Optional<KeySummary> key();

    /** Replaces the key of the provider without asking the provider about it. */
    KeySummary saveKey(ApiKey key);

    /** Does nothing when there is no key. */
    void deleteKey();
}
