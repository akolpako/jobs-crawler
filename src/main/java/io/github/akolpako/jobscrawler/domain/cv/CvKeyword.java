package io.github.akolpako.jobscrawler.domain.cv;

import io.github.akolpako.jobscrawler.domain.cv.advice.KeywordImportance;
import java.util.Objects;
import org.jspecify.annotations.Nullable;

/**
 * A word of the vacancy and whether the CV has it.
 *
 * @param importance {@code null} for a word told by its shape, which says nothing of how much the vacancy wants it
 */
public record CvKeyword(String term, @Nullable KeywordImportance importance, boolean found) {

    public CvKeyword {
        Objects.requireNonNull(term, "term");
    }
}
