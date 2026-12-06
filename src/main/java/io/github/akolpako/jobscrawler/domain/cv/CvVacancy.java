package io.github.akolpako.jobscrawler.domain.cv;

import java.util.Objects;
import org.jspecify.annotations.Nullable;

/**
 * What the checks of a CV read of a vacancy.
 *
 * @param text     {@code null} while the vacancy has no text
 * @param language the language of the original text as the translation names it; {@code null} when the vacancy is
 *     not translated, and the checks then tell it from the text
 */
public record CvVacancy(
        String role, @Nullable String text, @Nullable String language) {

    public CvVacancy {
        Objects.requireNonNull(role, "role");
    }
}
