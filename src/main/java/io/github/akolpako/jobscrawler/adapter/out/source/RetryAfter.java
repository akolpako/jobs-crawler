package io.github.akolpako.jobscrawler.adapter.out.source;

import java.time.Clock;
import java.time.Instant;
import java.time.ZonedDateTime;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import org.jspecify.annotations.Nullable;
import org.springframework.http.HttpHeaders;

/**
 * The {@code Retry-After} header of a blocking answer: seconds from now or an HTTP date. A value that is neither is
 * skipped, as is a negative one: the cooldown after the block holds the source anyway.
 */
public final class RetryAfter {

    private static final String HEADER = "Retry-After";
    /** More digits would overflow; such a wait is capped by the cooldown long before. */
    private static final int MAX_SECONDS_DIGITS = 12;

    private RetryAfter() {}

    /** {@code null} when the answer has no readable {@code Retry-After}. */
    public static @Nullable Instant of(HttpHeaders headers, Clock clock) {
        String value = headers.getFirst(HEADER);
        if (value == null || value.isBlank()) {
            return null;
        }
        String trimmed = value.strip();
        if (trimmed.chars().allMatch(Character::isDigit)) {
            return trimmed.length() > MAX_SECONDS_DIGITS
                    ? null
                    : clock.instant().plusSeconds(Long.parseLong(trimmed));
        }
        try {
            return ZonedDateTime.parse(trimmed, DateTimeFormatter.RFC_1123_DATE_TIME)
                    .toInstant();
        } catch (DateTimeParseException e) {
            return null;
        }
    }
}
