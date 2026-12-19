package io.github.akolpako.jobscrawler.application.port.out.config;

import java.util.List;

/**
 * What an archive has switched on, before it is compared with the database.
 *
 * @param enabledSources  ids of the sources the archive has on, whether the server has an adapter for them or not
 * @param scheduleEnabled whether the schedule of its settings is on; off when it has no settings or no schedule
 */
public record ArchivedSwitches(List<String> enabledSources, boolean scheduleEnabled) {

    public ArchivedSwitches {
        enabledSources = List.copyOf(enabledSources);
    }
}
