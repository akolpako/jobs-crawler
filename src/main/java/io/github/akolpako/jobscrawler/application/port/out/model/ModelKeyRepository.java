package io.github.akolpako.jobscrawler.application.port.out.model;

import io.github.akolpako.jobscrawler.application.port.out.shared.ConcurrentUpdateException;
import io.github.akolpako.jobscrawler.domain.model.ModelKey;
import io.github.akolpako.jobscrawler.domain.model.ProviderKind;
import java.util.Optional;

/**
 * Stores one key per provider. A key is written only by inserting a whole document, never by an update or a
 * replacement, whose bodies the store logs on DEBUG.
 */
public interface ModelKeyRepository {

    Optional<ModelKey> find(ProviderKind provider);

    /**
     * Creates the key of its provider when its version is {@code null}, replaces it otherwise.
     *
     * @return the key as stored, with its new version
     * @throws ConcurrentUpdateException when a key is stored already (creating) or with another version
     */
    ModelKey save(ModelKey key);

    /** Does nothing when the provider has no key. */
    void delete(ProviderKind provider);
}
