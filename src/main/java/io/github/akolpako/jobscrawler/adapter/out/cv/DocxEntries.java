package io.github.akolpako.jobscrawler.adapter.out.cv;

import io.github.akolpako.jobscrawler.domain.cv.CvRefusal;
import io.github.akolpako.jobscrawler.domain.shared.InvalidValueException;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.Map;
import java.util.TreeMap;
import java.util.function.Predicate;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;

/**
 * The parts of a zip a reader needs, unpacked within limits that stop a zip bomb: at most 300 entries, 20 MB unpacked
 * per part and 50 MB in all. The sizes the zip declares are not trusted: the bytes are counted as they unpack.
 */
final class DocxEntries {

    static final int MAX_ENTRIES = 300;
    static final long MAX_ENTRY_BYTES = 20L * 1024 * 1024;
    static final long MAX_TOTAL_BYTES = 50L * 1024 * 1024;
    private static final int CHUNK = 8192;

    private DocxEntries() {}

    /**
     * @param wanted the names of the parts to unpack; the others are only counted
     * @return the parts unpacked, by name in order
     */
    static Map<String, byte[]> unpack(byte[] zip, Predicate<String> wanted) {
        Map<String, byte[]> parts = new TreeMap<>();
        long total = 0;
        int entries = 0;
        try (ZipInputStream in = new ZipInputStream(new ByteArrayInputStream(zip))) {
            for (ZipEntry entry = in.getNextEntry(); entry != null; entry = in.getNextEntry()) {
                entries++;
                if (entries > MAX_ENTRIES) {
                    throw unreadable();
                }
                if (wanted.test(entry.getName())) {
                    byte[] part = readLimited(in, Math.min(MAX_ENTRY_BYTES, MAX_TOTAL_BYTES - total));
                    total += part.length;
                    parts.put(entry.getName(), part);
                }
            }
        } catch (IOException e) {
            throw new InvalidValueException(CvRefusal.UNREADABLE.with(), e);
        }
        return parts;
    }

    private static byte[] readLimited(InputStream in, long limit) throws IOException {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        byte[] chunk = new byte[CHUNK];
        long read = 0;
        for (int n = in.read(chunk); n >= 0; n = in.read(chunk)) {
            read += n;
            if (read > limit) {
                throw unreadable();
            }
            out.write(chunk, 0, n);
        }
        return out.toByteArray();
    }

    private static InvalidValueException unreadable() {
        return new InvalidValueException(CvRefusal.UNREADABLE.with());
    }
}
