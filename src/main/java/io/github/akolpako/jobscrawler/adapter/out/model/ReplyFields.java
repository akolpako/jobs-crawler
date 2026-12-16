package io.github.akolpako.jobscrawler.adapter.out.model;

import java.util.Arrays;
import java.util.Locale;
import org.jspecify.annotations.Nullable;

/** Checks of single fields of an answer the model gave; what fails is a {@link MalformedReplyException}. */
final class ReplyFields {

    private ReplyFields() {}

    static String required(@Nullable String value, String field) {
        if (value == null) {
            throw new MalformedReplyException("The field " + field + " is missing");
        }
        return value;
    }

    static String nonBlank(@Nullable String value, String field) {
        String given = required(value, field);
        if (given.isBlank()) {
            throw new MalformedReplyException("The field " + field + " is blank");
        }
        return given;
    }

    /**
     * Whether nothing of an optional object is filled: a model may send it with blank strings where it means to leave
     * it out.
     */
    static boolean allBlank(@Nullable String... values) {
        return Arrays.stream(values).allMatch(value -> value == null || value.isBlank());
    }

    static <E extends Enum<E>> E parse(Class<E> type, String key) {
        try {
            return Enum.valueOf(type, key.toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException e) {
            throw new MalformedReplyException("Unknown " + type.getSimpleName() + " " + key);
        }
    }
}
