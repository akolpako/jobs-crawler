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

    /**
     * Asks the provider for the models of the new key and only then stores it with that answer, so a key the provider
     * refuses is never stored and a key stored before stays as it was. When the provider cannot be asked, the key is
     * stored all the same: an outage of the provider must not block the setup, and the start of a run asks again.
     *
     * @return the stored key, with the outcome {@code accepted} or {@code unreachable}
     * @throws io.github.akolpako.jobscrawler.domain.shared.InvalidValueException when the provider refused the key
     */
    KeySummary saveKey(ApiKey key);

    /**
     * Asks the provider for the models of the key and stores the outcome with them.
     *
     * @return the key with the outcome of this check
     * @throws io.github.akolpako.jobscrawler.domain.shared.InvalidValueException when there is no key or the provider
     *     refused it
     * @throws ProviderUnreachableException when the provider could not be asked
     */
    KeySummary checkKey();

    /** Does nothing when there is no key. */
    void deleteKey();
}
