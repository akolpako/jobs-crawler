package io.github.akolpako.jobscrawler.application.port.in.config;

/** Writes the whole database as a {@code full} archive, to move it to another server or keep it. */
public interface ExportFullUseCase {

    /**
     * Every collection of data as it is stored, one file per collection, the manifest last: an archive cut off on
     * the way has no manifest. Works on an empty database too.
     */
    void exportFull(ArchiveSink sink);
}
