package io.github.akolpako.jobscrawler.application.port.out.cv;

import java.util.Objects;
import org.jspecify.annotations.Nullable;

/**
 * What a call for recommendations reads of a vacancy.
 *
 * @param company {@code null} when the site did not give one
 * @param city    {@code null} when the site did not give one
 * @param text    at most as long as the server sends a provider; empty when the vacancy has none
 */
public record FitVacancy(
        String role, @Nullable String company, @Nullable String city, String text) {

    public FitVacancy {
        Objects.requireNonNull(role, "role");
        Objects.requireNonNull(text, "text");
    }
}
