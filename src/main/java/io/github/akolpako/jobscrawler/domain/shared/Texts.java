package io.github.akolpako.jobscrawler.domain.shared;

import java.util.Locale;
import java.util.Set;
import org.jspecify.annotations.Nullable;

public final class Texts {

    private static final Set<String> WORDS_FOR_NO_VALUE = Set.of("null", "undefined");

    private Texts() {}

    public static String requireNonBlank(@Nullable String value, String name) {
        if (value == null || value.isBlank()) {
            throw new InvalidValueException(SharedRefusal.BLANK.with(name));
        }
        return value;
    }

    /** The value stripped; {@code null} when it is {@code null} or blank. */
    public static @Nullable String blankToNull(@Nullable String value) {
        return value == null || value.isBlank() ? null : value.strip();
    }

    /**
     * An optional fact of a site, stripped; {@code null} when it is {@code null} or blank, or is the word
     * {@code null} or {@code undefined} in any case, which a site writes where it has no value.
     */
    public static @Nullable String factOrNull(@Nullable String value) {
        String fact = blankToNull(value);
        return fact == null || WORDS_FOR_NO_VALUE.contains(fact.toLowerCase(Locale.ROOT)) ? null : fact;
    }
}
