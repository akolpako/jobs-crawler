package io.github.akolpako.jobscrawler.domain.config;

import java.util.Objects;

/**
 * What one pass word let through.
 *
 * @param passed   the titles that pass and have this word
 * @param unique   of those, the titles no other pass word would let through
 * @param outcomes what became of the vacancies of {@code passed}
 */
public record PassWordUse(String word, int passed, int unique, TitleOutcomes outcomes) {

    public PassWordUse {
        Objects.requireNonNull(word, "word");
        Objects.requireNonNull(outcomes, "outcomes");
    }
}
