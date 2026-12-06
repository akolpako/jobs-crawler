package io.github.akolpako.jobscrawler.domain.cv;

import java.util.Objects;

/** A file of a CV as the server read it: its format, told by its content, and what it holds. */
public record ReadFile(CvFormat format, CvExtract extract) {

    public ReadFile {
        Objects.requireNonNull(format, "format");
        Objects.requireNonNull(extract, "extract");
    }
}
