package io.github.akolpako.jobscrawler.domain.vacancy;

import io.github.akolpako.jobscrawler.domain.shared.Texts;
import java.util.Objects;

/**
 * A file of an application on the user's computer. The path is a plain string as the skill passed it: the
 * server never opens, checks or parses it.
 */
public record FileRef(Kind kind, String path) {

    public FileRef {
        Objects.requireNonNull(kind, "kind");
        Texts.requireNonBlank(path, "path");
    }

    /** What the file is. */
    public enum Kind {
        CV,
        LETTER,
        OTHER
    }
}
