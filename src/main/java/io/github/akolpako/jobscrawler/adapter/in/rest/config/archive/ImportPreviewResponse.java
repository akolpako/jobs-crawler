package io.github.akolpako.jobscrawler.adapter.in.rest.config.archive;

import io.github.akolpako.jobscrawler.adapter.in.rest.shared.KeysOf;
import io.github.akolpako.jobscrawler.application.port.in.config.ArchiveScope;
import io.github.akolpako.jobscrawler.application.port.in.config.ImportPreview;
import java.util.List;
import org.jspecify.annotations.Nullable;

/**
 * @param exportedAt   as the manifest gives it; {@code null} when it gives none
 * @param reevaluation evaluated vacancies a {@code config} import sends back to the checks; 0 for {@code full}
 */
record ImportPreviewResponse(
        @KeysOf(ArchiveScope.class) String scope,
        int schemaVersion,
        @Nullable String exportedAt,
        List<CollectionCountResponse> collections,
        int reevaluation) {

    static ImportPreviewResponse from(ImportPreview preview) {
        return new ImportPreviewResponse(
                preview.scope().key(),
                preview.schemaVersion(),
                preview.exportedAt(),
                preview.collections().stream()
                        .map(CollectionCountResponse::from)
                        .toList(),
                preview.reevaluation());
    }
}
