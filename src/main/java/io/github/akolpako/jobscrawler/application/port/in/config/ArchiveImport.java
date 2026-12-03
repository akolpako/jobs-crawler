package io.github.akolpako.jobscrawler.application.port.in.config;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Objects;
import java.util.SequencedMap;

/**
 * What an import wrote.
 *
 * @param schemaVersion the schema of the archive; the database went through the steps from it to this server's
 * @param written       documents written by collection: every collection of a {@code full} archive; for a
 *                      {@code config} archive the settings, the sources replaced, the criteria saved as a new version
 *                      and the companies added
 */
public record ArchiveImport(ArchiveScope scope, int schemaVersion, SequencedMap<String, Long> written) {

    public ArchiveImport {
        Objects.requireNonNull(scope, "scope");
        written = Collections.unmodifiableSequencedMap(new LinkedHashMap<>(written));
    }
}
