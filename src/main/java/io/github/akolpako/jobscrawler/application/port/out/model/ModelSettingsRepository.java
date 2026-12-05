package io.github.akolpako.jobscrawler.application.port.out.model;

import io.github.akolpako.jobscrawler.application.port.out.shared.ConcurrentUpdateException;
import io.github.akolpako.jobscrawler.domain.model.ModelSettings;
import java.util.Optional;

/** Stores the single {@link ModelSettings} document of this machine. */
public interface ModelSettingsRepository {

    /** Empty until the settings are saved for the first time. */
    Optional<ModelSettings> find();

    /**
     * Creates the settings when their version is {@code null}, replaces them otherwise.
     *
     * @return the settings as stored, with their new version
     * @throws ConcurrentUpdateException when settings are stored already (creating) or with another version
     */
    ModelSettings save(ModelSettings settings);
}
