package io.github.akolpako.jobscrawler.application.port.in.config;

import java.nio.file.Path;

/** Fills what the database lacks from a preset on start. */
public interface LoadPresetUseCase {

    /**
     * Adds the parts of the preset the database does not have: the settings when there are none, each source config
     * whose id is not stored, the criteria when no version is stored, and each company the database knows by none of
     * its names. What the database has is never replaced.
     *
     * @param preset directory of an unpacked {@code config} archive
     * @return what was added
     * @throws io.github.akolpako.jobscrawler.application.port.out.config.InvalidArchiveException when the preset cannot be
     *         read; nothing is saved then
     */
    PresetLoad load(Path preset);
}
