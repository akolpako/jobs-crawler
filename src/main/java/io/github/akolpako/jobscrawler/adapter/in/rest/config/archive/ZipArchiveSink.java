package io.github.akolpako.jobscrawler.adapter.in.rest.config.archive;

import io.github.akolpako.jobscrawler.application.port.in.config.ArchiveSink;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.Iterator;
import java.util.stream.Stream;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

/** Packs the files of one export into a zip as they come; the entry of a file opens with its first line. */
final class ZipArchiveSink implements ArchiveSink {

    private static final byte[] LINE_BREAK = "\n".getBytes(StandardCharsets.UTF_8);

    private final ZipOutputStream zip;

    ZipArchiveSink(ZipOutputStream zip) {
        this.zip = zip;
    }

    @Override
    public long file(String name, Stream<String> lines) {
        try (lines) {
            Iterator<String> next = lines.iterator();
            if (!next.hasNext()) {
                return 0;
            }
            zip.putNextEntry(new ZipEntry(name));
            long written = 0;
            while (next.hasNext()) {
                zip.write(next.next().getBytes(StandardCharsets.UTF_8));
                zip.write(LINE_BREAK);
                written++;
            }
            zip.closeEntry();
            return written;
        } catch (IOException e) {
            throw new UncheckedIOException("Cannot pack " + name, e);
        }
    }
}
