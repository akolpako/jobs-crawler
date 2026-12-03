package io.github.akolpako.jobscrawler.adapter.in.rest.config;

import io.github.akolpako.jobscrawler.application.port.in.config.ArchiveImport;
import java.util.Map;

/** @param written documents written by collection, see {@link ArchiveImport#written()} */
record ImportResponse(String scope, int schemaVersion, Map<String, Long> written) {

    static ImportResponse from(ArchiveImport done) {
        return new ImportResponse(done.scope().key(), done.schemaVersion(), done.written());
    }
}
