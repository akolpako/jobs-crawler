package io.github.akolpako.jobscrawler.domain.run;

import java.util.Objects;

/**
 * The models a run of the built-in evaluation works with, chosen once before its first batch.
 *
 * @param small         the model of the filter, the places and the translation
 * @param large         the model of the rating and the briefs
 * @param smallFallback whether the tier gave the small role another model than the first of its list
 * @param largeFallback whether the tier gave the large role another model than the first of its list
 */
public record ChosenModels(String small, String large, boolean smallFallback, boolean largeFallback) {

    public ChosenModels {
        Objects.requireNonNull(small, "small");
        Objects.requireNonNull(large, "large");
    }
}
