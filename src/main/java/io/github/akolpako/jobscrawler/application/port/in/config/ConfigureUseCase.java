package io.github.akolpako.jobscrawler.application.port.in.config;

import io.github.akolpako.jobscrawler.domain.config.Settings;
import io.github.akolpako.jobscrawler.domain.config.SourceConfig;
import io.github.akolpako.jobscrawler.domain.config.SourceLocation;
import io.github.akolpako.jobscrawler.domain.shared.InvalidValueException;
import java.util.List;
import java.util.Optional;

/**
 * Reads and changes what the user configures: settings and source configs. A change is written over the version the
 * user read: when someone saved in between, it is refused and the user reads again.
 */
public interface ConfigureUseCase {

    /** Empty until a preset or an archive configures the database. */
    Optional<Settings> settings();

    /**
     * Replaces the settings stored with {@code settings.version()}. Changed title rules apply to new cards at once
     * and to the rejected vacancies at the start of the next collection.
     *
     * @return the settings as stored, with their new version
     * @throws io.github.akolpako.jobscrawler.application.port.out.shared.ConcurrentUpdateException when the stored
     *         settings have another version, or none are stored
     */
    Settings saveSettings(Settings settings);

    /**
     * Every source config with its badge, today's requests and when it may run next; ordered by source id. A config
     * this server has no adapter for comes without a badge.
     */
    List<SourceOverview> sources();

    /**
     * A new location at a stored place, its query the name of the place (a country's in English). The query is taken
     * this once: renaming or merging the place later does not change what the site gets.
     *
     * @throws InvalidValueException when no place has {@code placeId}
     */
    SourceLocation locationAt(String placeId);

    /**
     * Replaces the config of a source stored with {@code config.version()}. Sources are adapters in the code: a config
     * can be changed, not added, and only while the server has its adapter.
     *
     * @return the config as stored, with its new version
     * @throws UnknownSourceException        when no config has the id of {@code config}
     * @throws InvalidValueException         when a location is linked to a place that is not stored and was not
     *                                       linked before
     * @throws SourceWithoutAdapterException when the server has no adapter for it
     * @throws io.github.akolpako.jobscrawler.application.port.out.shared.ConcurrentUpdateException when the stored config
     *         has another version
     */
    SourceConfig saveSource(SourceConfig config);

    /**
     * Stores the default config of every adapter that has none, switched off; called on startup after
     * the preset, which may give its own, and after a full import. A config another instance stored first is left as
     * it is.
     *
     * @return the ids of the sources added, ordered
     */
    List<String> addMissingSources();
}
