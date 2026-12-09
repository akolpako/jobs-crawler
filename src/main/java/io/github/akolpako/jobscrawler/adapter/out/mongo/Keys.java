package io.github.akolpako.jobscrawler.adapter.out.mongo;

import java.util.Locale;
import org.jspecify.annotations.Nullable;

/** Enums are stored as lower-case keys: {@code TITLE_REJECTED} becomes {@code title_rejected}. */
public final class Keys {

    private Keys() {}

    public static String of(Enum<?> value) {
        return value.name().toLowerCase(Locale.ROOT);
    }

    static @Nullable String ofNullable(@Nullable Enum<?> value) {
        return value == null ? null : of(value);
    }

    public static <E extends Enum<E>> E parse(Class<E> type, String key) {
        return Enum.valueOf(type, key.toUpperCase(Locale.ROOT));
    }

    static <E extends Enum<E>> @Nullable E parseNullable(Class<E> type, @Nullable String key) {
        return key == null ? null : parse(type, key);
    }
}
