package io.github.akolpako.jobscrawler.adapter.in.rest.config;

import io.github.akolpako.jobscrawler.adapter.in.rest.shared.InvalidRequestException;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Comparator;
import java.util.regex.Pattern;
import java.util.stream.Stream;
import java.util.zip.ZipEntry;
import java.util.zip.ZipException;
import java.util.zip.ZipInputStream;

/**
 * A zip from the request unpacked into a directory of its own, which closing deletes. The archive's files lie at its
 * top: a zip with folders, or one that unpacks to more than {@link #MAX_BYTES}, is refused before anything is read.
 */
final class UploadedArchive implements AutoCloseable {

    /** Far above a year of vacancies with the towns of several countries. */
    static final long MAX_BYTES = 1L << 30;

    private static final Pattern FILE_NAME = Pattern.compile("[A-Za-z0-9_-][A-Za-z0-9._-]*");
    private static final int BUFFER = 64 * 1024;

    private final Path directory;

    private UploadedArchive(Path directory) {
        this.directory = directory;
    }

    static UploadedArchive unpack(InputStream body) {
        Path directory = createDirectory();
        UploadedArchive archive = new UploadedArchive(directory);
        try (ZipInputStream zip = new ZipInputStream(body, StandardCharsets.UTF_8)) {
            long unpacked = 0;
            for (ZipEntry entry = zip.getNextEntry(); entry != null; entry = zip.getNextEntry()) {
                unpacked += archive.write(entry, zip, MAX_BYTES - unpacked);
            }
            return archive;
        } catch (ZipException e) {
            archive.close();
            throw new InvalidRequestException("The body is not a zip archive: " + e.getMessage());
        } catch (IOException e) {
            archive.close();
            throw new UncheckedIOException("Cannot unpack the archive", e);
        } catch (RuntimeException e) {
            archive.close();
            throw e;
        }
    }

    Path directory() {
        return directory;
    }

    @Override
    public void close() {
        try (Stream<Path> files = Files.walk(directory)) {
            for (Path path : files.sorted(Comparator.reverseOrder()).toList()) {
                Files.deleteIfExists(path);
            }
        } catch (IOException e) {
            throw new UncheckedIOException("Cannot delete the unpacked archive " + directory, e);
        }
    }

    private long write(ZipEntry entry, InputStream content, long left) throws IOException {
        String name = entry.getName();
        if (entry.isDirectory() || !FILE_NAME.matcher(name).matches()) {
            throw new InvalidRequestException(
                    "The archive holds '" + name + "': only files at the top of the archive are read");
        }
        long written = 0;
        byte[] buffer = new byte[BUFFER];
        try (OutputStream file = Files.newOutputStream(directory.resolve(name))) {
            for (int read = content.read(buffer); read >= 0; read = content.read(buffer)) {
                written += read;
                if (written > left) {
                    throw new InvalidRequestException("The archive unpacks to more than " + (MAX_BYTES >> 20) + " MB");
                }
                file.write(buffer, 0, read);
            }
        }
        return written;
    }

    private static Path createDirectory() {
        try {
            return Files.createTempDirectory("jobs-import-");
        } catch (IOException e) {
            throw new UncheckedIOException("Cannot create a directory for the archive", e);
        }
    }
}
