package io.github.akolpako.jobscrawler.application.port.out.config;

import java.time.Instant;
import java.util.SequencedMap;

/** Writes a {@code config} archive in the format {@link ConfigArchiveReader} reads, such as a preset. */
public interface ConfigArchiveWriter {

    /**
     * @param schemaVersion goes to the manifest: the schema version of the database the archive comes from
     * @param exportedAt    goes to the manifest, for information only
     * @return the files of the unpacked archive by name, {@code manifest.json} first; a collection without documents
     *         has no file
     */
    SequencedMap<String, String> write(ConfigArchive archive, int schemaVersion, Instant exportedAt);
}
