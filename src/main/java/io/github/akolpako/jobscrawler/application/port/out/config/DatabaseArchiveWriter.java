package io.github.akolpako.jobscrawler.application.port.out.config;

import io.github.akolpako.jobscrawler.application.port.in.config.ArchiveSink;
import java.time.Instant;

/** Writes the documents of the database, as they are stored, to a {@code full} archive. */
public interface DatabaseArchiveWriter {

    /**
     * Each collection is read once and on its own: the files are not one moment of the database, as an archive
     * taken during a collection run would not be either. The manifest is written last, its counts are the lines
     * written.
     *
     * @param schemaVersion goes to the manifest: the schema version of the database
     * @param exportedAt    goes to the manifest, for information only
     */
    void write(int schemaVersion, Instant exportedAt, ArchiveSink sink);
}
