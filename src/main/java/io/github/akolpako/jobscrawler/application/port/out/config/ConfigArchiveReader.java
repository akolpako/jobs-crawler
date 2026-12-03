package io.github.akolpako.jobscrawler.application.port.out.config;

import java.nio.file.Path;

/** Reads an unpacked {@code config} archive, such as a preset. */
public interface ConfigArchiveReader {

    /**
     * Reads and validates the whole archive before returning anything.
     *
     * @param directory holds {@code manifest.json} and one {@code <collection>.jsonl} per collection
     * @throws InvalidArchiveException when the directory is missing, the manifest does not match the files, the
     *                                 archive is not a {@code config} archive, its schema is newer than the server's,
     *                                 or a document is malformed
     */
    ConfigArchive read(Path directory);
}
