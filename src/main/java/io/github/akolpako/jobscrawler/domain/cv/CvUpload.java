package io.github.akolpako.jobscrawler.domain.cv;

import io.github.akolpako.jobscrawler.domain.shared.InvalidValueException;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.Objects;

/** A file the user uploads as the CV, before it is read. */
public final class CvUpload {

    public static final int MAX_MEGABYTES = 5;
    public static final long MAX_BYTES = MAX_MEGABYTES * 1024L * 1024L;
    private static final int MAX_NAME = 200;
    private static final String NAMELESS = "cv";

    private final String fileName;
    private final byte[] bytes;

    /**
     * @param fileName the name the browser gave; it may hold the name of a person and never goes to the log
     * @throws InvalidValueException when the file is empty or larger than {@link #MAX_MEGABYTES} MB
     */
    public CvUpload(String fileName, byte[] bytes) {
        Objects.requireNonNull(fileName, "fileName");
        Objects.requireNonNull(bytes, "bytes");
        if (bytes.length > MAX_BYTES) {
            throw new InvalidValueException(CvRefusal.TOO_LARGE.with(MAX_MEGABYTES));
        }
        if (bytes.length == 0) {
            throw new InvalidValueException(CvRefusal.UNREADABLE.with());
        }
        String name = fileName.strip();
        this.fileName = name.isEmpty() ? NAMELESS : name.substring(0, Math.min(name.length(), MAX_NAME));
        this.bytes = bytes.clone();
    }

    public String fileName() {
        return fileName;
    }

    public byte[] bytes() {
        return bytes.clone();
    }

    public int size() {
        return bytes.length;
    }

    /** Tells the same file uploaded again. */
    public String sha256() {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(bytes));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("Every JVM has SHA-256", e);
        }
    }
}
