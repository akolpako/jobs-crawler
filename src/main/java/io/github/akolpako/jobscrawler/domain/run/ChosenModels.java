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
 * @param smallFallback  whether the tier gave the small role another model than the first of its list; true without
 *     {@code smallInsteadOf} in records written before runs kept the replaced model
 * @param largeFallback  the same for the large role
 */
public record ChosenModels(
        String small,
        String large,
        @Nullable String smallInsteadOf,
        @Nullable String largeInsteadOf,
        boolean smallFallback,
        boolean largeFallback) {

    public ChosenModels {
        Objects.requireNonNull(small, "small");
        Objects.requireNonNull(large, "large");
        if (smallInsteadOf != null && !smallFallback || largeInsteadOf != null && !largeFallback) {
            throw new IllegalArgumentException("A replaced model without a fallback");
        }
    }

    /** Models whose fallbacks follow from the replaced models. */
    public ChosenModels(String small, String large, @Nullable String smallInsteadOf, @Nullable String largeInsteadOf) {
        this(small, large, smallInsteadOf, largeInsteadOf, smallInsteadOf != null, largeInsteadOf != null);
    }
}
