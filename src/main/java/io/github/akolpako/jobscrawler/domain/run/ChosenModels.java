package io.github.akolpako.jobscrawler.domain.run;

import java.util.Objects;
import org.jspecify.annotations.Nullable;

/**
 * The models a run of the built-in evaluation works with, chosen once before its first batch.
 *
 * @param small         the model of the filter, the places and the translation
 * @param large         the model of the rating and the briefs
 * @param smallInsteadOf the first model of the tier's list, when the tier gave the small role another one; {@code
 *     null} when it gave the first, when the user chose by hand, and in records written before runs kept it
 * @param largeInsteadOf the same for the large role
 */
public record ChosenModels(
        String small,
        String large,
        @Nullable String smallInsteadOf,
        @Nullable String largeInsteadOf) {

    public ChosenModels {
        Objects.requireNonNull(small, "small");
        Objects.requireNonNull(large, "large");
    }

    /** Whether the tier gave the small role another model than the first of its list. */
    public boolean smallFallback() {
        return smallInsteadOf != null;
    }

    /** Whether the tier gave the large role another model than the first of its list. */
    public boolean largeFallback() {
        return largeInsteadOf != null;
    }
}
