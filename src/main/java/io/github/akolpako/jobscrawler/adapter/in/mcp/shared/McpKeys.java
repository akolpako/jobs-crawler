package io.github.akolpako.jobscrawler.adapter.in.mcp.shared;

import io.github.akolpako.jobscrawler.domain.shared.InvalidValueException;
import java.util.Arrays;
import java.util.Locale;
import org.jspecify.annotations.Nullable;

/**
 * Enums travel as lower-case keys, as in the REST API and the database: {@code TITLE_REJECTED} is
 * {@code title_rejected}.
 */
public final class McpKeys {

    private McpKeys() {}

    public static String of(Enum<?> value) {
        return value.name().toLowerCase(Locale.ROOT);
    }

    public static @Nullable String ofNullable(@Nullable Enum<?> value) {
        return value == null ? null : of(value);
    }

    /** @throws InvalidValueException naming the allowed keys when {@code key} names no constant of {@code type} */
    public static <E extends Enum<E>> E parse(Class<E> type, String key, String parameter) {
        for (E constant : type.getEnumConstants()) {
            if (of(constant).equals(key)) {
                return constant;
            }
        }
        throw new InvalidValueException(McpRefusal.UNKNOWN_KEY.with(
                parameter,
                key,
                Arrays.stream(type.getEnumConstants()).map(McpKeys::of).toList().toString()));
    }
}
