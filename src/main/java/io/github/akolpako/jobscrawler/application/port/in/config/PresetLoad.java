package io.github.akolpako.jobscrawler.application.port.in.config;

/**
 * What loading a preset added to the database.
 *
 * @param settings  whether the settings were added
 * @param sources   number of source configs added
 * @param criteria  whether the criteria were added as the first version
 * @param companies number of companies added
 */
public record PresetLoad(boolean settings, int sources, boolean criteria, int companies) {

    /** Whether the database already had everything the preset holds. */
    public boolean nothingAdded() {
        return !settings && sources == 0 && !criteria && companies == 0;
    }
}
