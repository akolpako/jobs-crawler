package io.github.akolpako.jobscrawler.application.port.in.cv;

import io.github.akolpako.jobscrawler.domain.cv.CvFormat;
import java.util.Objects;

/** The file of the CV as it was uploaded. */
public final class CvFile {

    private final String fileName;
    private final CvFormat format;
    private final byte[] bytes;

    public CvFile(String fileName, CvFormat format, byte[] bytes) {
        this.fileName = Objects.requireNonNull(fileName, "fileName");
        this.format = Objects.requireNonNull(format, "format");
        this.bytes = bytes.clone();
    }

    public String fileName() {
        return fileName;
    }

    public CvFormat format() {
        return format;
    }

    public byte[] bytes() {
        return bytes.clone();
    }
}
