package io.github.akolpako.jobscrawler.adapter.in.rest.config.archive;

import io.github.akolpako.jobscrawler.adapter.in.rest.shared.KeysOf;
import io.github.akolpako.jobscrawler.application.port.in.config.ArchiveScope;
import io.github.akolpako.jobscrawler.application.port.in.config.ImportPreview;
import java.util.List;
import org.jspecify.annotations.Nullable;

/**
 * @param exportedAt   as the manifest gives it; {@code null} when it gives none
 * @param reevaluation evaluated vacancies a {@code config} import sends back to the checks; 0 for {@code full}
 * @param switchedOnSources ids of the sources the import switches on: on in the archive, off or absent now, and ones
 *                     the server can collect; ordered by id
 * @param scheduleEnabled whether the schedule is on after the import, so those sources are collected on their own
 */
record ImportPreviewResponse(
        @KeysOf(ArchiveScope.class) String scope,
        int schemaVersion,
        @Nullable String exportedAt,
        List<CollectionCountResponse> collections,
        int reevaluation,
        List<String> switchedOnSources,
        boolean scheduleEnabled) {

    static ImportPreviewResponse from(ImportPreview preview) {
        return new ImportPreviewResponse(
                preview.scope().key(),
                preview.schemaVersion(),
                preview.exportedAt(),
                preview.collections().stream()
                        .map(CollectionCountResponse::from)
                        .toList(),
                preview.reevaluation(),
                preview.switchedOnSources(),
                preview.scheduleEnabled());
    }
}
