package io.github.akolpako.jobscrawler.domain.shared;

import java.util.Arrays;
import java.util.Locale;
import java.util.stream.Collectors;

/** The language the user reads and the server and the agent write in. */
public enum MainLanguage {
    EN,
    RU,
    DE;

    /** The lower-case key clients send and see: {@code ru}. */
    public String key() {
        return name().toLowerCase(Locale.ROOT);
    }

    /**
     * The language of a key, exactly as {@link #key()} writes it.
     *
     * @throws InvalidValueException when the key is unknown
     */
    public static MainLanguage of(String key) {
        return Arrays.stream(values())
                .filter(candidate -> candidate.key().equals(key))
                .findFirst()
                .orElseThrow(() -> new InvalidValueException("Unknown language '" + key + "', use one of: "
                        + Arrays.stream(values()).map(MainLanguage::key).collect(Collectors.joining(", "))));
    }
}
