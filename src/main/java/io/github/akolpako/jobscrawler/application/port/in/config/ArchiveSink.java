package io.github.akolpako.jobscrawler.application.port.in.config;

import java.util.stream.Stream;

/** Where an archive goes file by file as it is written, such as a zip on its way to the client. */
public interface ArchiveSink {

    /**
     * Writes each line followed by a line break and closes {@code lines}. A file without lines is not written: a
     * collection without documents has no file.
     *
     * @return how many lines were written
     */
    long file(String name, Stream<String> lines);
}
