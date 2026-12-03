package io.github.akolpako.jobscrawler.application.port.in.config;

import io.github.akolpako.jobscrawler.application.port.in.shared.SettingsNotConfiguredException;

/** Writes what the user configured as a {@code config} archive. */
public interface ExportConfigUseCase {

    /**
     * The sources, the settings, the active criteria and the companies without briefs, in the format a preset is read
     * in: loading the archive into an empty database gives the same configuration.
     *
     * @throws SettingsNotConfiguredException when the database has no settings: a config archive cannot be read
     *                                        without them
     */
    ConfigExport exportConfig();
}
