package io.github.akolpako.jobscrawler.application.port.out.config;

import io.github.akolpako.jobscrawler.application.port.out.shared.ConcurrentUpdateException;
import io.github.akolpako.jobscrawler.domain.config.Settings;
import java.util.Optional;

/** Stores the single {@link Settings} document. */
public interface SettingsRepository {

    /** Empty until settings are saved for the first time. */
    Optional<Settings> find();

    /**
     * Creates the settings when their version is {@code null}, replaces them otherwise.
     *
     * @return the settings as stored, with their new version
     * @throws ConcurrentUpdateException when settings are stored already (creating) or with another version
     */
    Settings save(Settings settings);
}
