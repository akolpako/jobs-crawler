package io.github.akolpako.jobscrawler.domain.model;

import io.github.akolpako.jobscrawler.domain.shared.InvalidValueException;
import java.util.Objects;

/**
 * The secret a provider knows the user by. It is checked by its form only, and {@link #toString()} shows only its
 * last characters, so a key in a log line or an exception text gives nothing away. A refusal names neither the value
 * nor its length.
 */
public record ApiKey(String value) {

    public static final int MIN_LENGTH = 20;
    public static final int MAX_LENGTH = 300;
    private static final int HINT_LENGTH = 4;
    private static final char FIRST_PRINTABLE = '!';
    private static final char LAST_PRINTABLE = '~';

    public ApiKey {
        Objects.requireNonNull(value, "value");
        if (!wellFormed(value)) {
            throw new InvalidValueException(ModelRefusal.KEY_FORMAT.with());
        }
    }

    /** The last characters, by which the user tells keys apart. */
    public String hint() {
        return value.substring(value.length() - HINT_LENGTH);
    }

    @Override
    public String toString() {
        return "ApiKey[…" + hint() + "]";
    }

    private static boolean wellFormed(String value) {
        return value.length() >= MIN_LENGTH
                && value.length() <= MAX_LENGTH
                && value.chars().allMatch(c -> c >= FIRST_PRINTABLE && c <= LAST_PRINTABLE);
    }
}
