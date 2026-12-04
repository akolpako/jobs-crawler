package io.github.akolpako.jobscrawler.domain.shared;

import org.jspecify.annotations.Nullable;

public final class Texts {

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
}
