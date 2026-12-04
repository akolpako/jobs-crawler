package io.github.akolpako.jobscrawler.adapter.in.rest.shared;

import java.util.Locale;
import org.jspecify.annotations.Nullable;

/** Enums travel as lower-case keys, the same as in the database: {@code TITLE_REJECTED} is {@code title_rejected}. */
public final class ApiKeys {

    private ApiKeys() {}

    public static String of(Enum<?> value) {
        return value.name().toLowerCase(Locale.ROOT);
    }

    public static @Nullable String ofNullable(@Nullable Enum<?> value) {
        return value == null ? null : of(value);
    }

    /** @throws InvalidRequestException when {@code key} names no constant of {@code type} */
    public static <E extends Enum<E>> E parse(Class<E> type, String key, String parameter) {
        for (E constant : type.getEnumConstants()) {
            if (of(constant).equals(key)) {
                return constant;
            }
        }
        throw new InvalidRequestException(RestRefusal.UNKNOWN_KEY.with(parameter, key));
    }
}
