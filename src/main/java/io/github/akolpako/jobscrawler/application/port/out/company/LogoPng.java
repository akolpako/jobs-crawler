package io.github.akolpako.jobscrawler.application.port.out.company;

import java.util.Arrays;
import java.util.Objects;

/** An employer's logo as the server keeps it: a PNG of {@value #SIZE} by {@value #SIZE} pixels. */
public final class LogoPng {

    /** The width and the height of every stored logo. */
    public static final int SIZE = 128;

    private final byte[] bytes;

    public LogoPng(byte[] bytes) {
        Objects.requireNonNull(bytes, "bytes");
        if (bytes.length == 0) {
            throw new IllegalArgumentException("a logo has bytes");
        }
        this.bytes = bytes.clone();
    }

    public byte[] bytes() {
        return bytes.clone();
    }

    @Override
    public boolean equals(Object other) {
        return other instanceof LogoPng that && Arrays.equals(bytes, that.bytes);
    }

    @Override
    public int hashCode() {
        return Arrays.hashCode(bytes);
    }

    @Override
    public String toString() {
        return "LogoPng[" + bytes.length + " bytes]";
    }
}
