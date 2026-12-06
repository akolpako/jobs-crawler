package io.github.akolpako.jobscrawler.application.cv;

import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.Objects;

/** The guides of the recommendations on the CV, kept as resources of the server and read once. */
public final class CvGuides {

    private final String review;
    private final String fit;

    public CvGuides() {
        this.review = read("cv-review");
        this.fit = read("cv-fit");
    }

    /** How to write the general recommendations. */
    public String review() {
        return review;
    }

    /** How to write the recommendations for a vacancy. */
    public String fit() {
        return fit;
    }

    private static String read(String name) {
        String resource = "/guides/" + name + ".md";
        try (InputStream in =
                Objects.requireNonNull(CvGuides.class.getResourceAsStream(resource), resource + " is in the jar")) {
            return new String(in.readAllBytes(), StandardCharsets.UTF_8).strip();
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }
}
