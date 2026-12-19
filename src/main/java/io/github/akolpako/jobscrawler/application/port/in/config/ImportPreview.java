package io.github.akolpako.jobscrawler.application.port.in.config;

import java.util.List;
import java.util.Objects;
import org.jspecify.annotations.Nullable;

/**
 * What an import of a checked archive would replace, for the user to confirm.
 *
 * @param exportedAt  as the manifest gives it; {@code null} when it gives none
 * @param collections  the collections the scope of the archive carries
 * @param reevaluation the evaluated vacancies a {@code config} import sends back to the checks by the criteria and
 *                     the {@code reevaluateDays} of the archive; 0 for {@code full}, which evaluates nothing again
 * @param switchedOnSources ids of the sources the import switches on, ordered: on in the archive, off or absent in
 *                     the database, and with an adapter in the server
 * @param scheduleEnabled whether the schedule of the settings is on after the import
 */
public record ImportPreview(
        ArchiveScope scope,
        int schemaVersion,
        @Nullable String exportedAt,
        List<CollectionCount> collections,
        int reevaluation,
        List<String> switchedOnSources,
        boolean scheduleEnabled) {

    public ImportPreview {
        Objects.requireNonNull(scope, "scope");
        collections = List.copyOf(collections);
        switchedOnSources = List.copyOf(switchedOnSources);
    }
}
