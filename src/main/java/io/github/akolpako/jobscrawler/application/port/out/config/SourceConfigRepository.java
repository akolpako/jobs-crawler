package io.github.akolpako.jobscrawler.application.port.out.config;

import io.github.akolpako.jobscrawler.application.port.out.shared.ConcurrentUpdateException;
import io.github.akolpako.jobscrawler.domain.config.SourceConfig;
import java.util.List;
import java.util.Optional;

/** Stores one {@link SourceConfig} per source id. */
public interface SourceConfigRepository {

    /** Ordered by source id. */
    List<SourceConfig> findAll();

    Optional<SourceConfig> findById(String id);

    /**
     * Creates the config when its version is {@code null}, replaces the config with the same id otherwise.
     *
     * @return the config as stored, with its new version
     * @throws ConcurrentUpdateException when the config is stored already (creating) or with another version
     */
    SourceConfig save(SourceConfig config);

    /**
     * Deletes the config stored with {@code config.version()}; does nothing when none is stored with its id.
     *
     * @throws IllegalArgumentException  when the config has no version
     * @throws ConcurrentUpdateException when the stored config has another version
     */
    void delete(SourceConfig config);
}
