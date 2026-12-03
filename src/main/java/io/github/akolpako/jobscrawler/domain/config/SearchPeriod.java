package io.github.akolpako.jobscrawler.domain.config;

import java.time.Duration;
import java.time.Instant;
import java.util.Objects;
import org.jspecify.annotations.Nullable;

/**
 * How far back a search of a source that filters by publication time looks: from the start of its last complete
 * search to now, so nothing published in between is missed, but at least a day and at most 30 days. Without a
 * complete search a week.
 */
public final class SearchPeriod {

    public static final Duration SHORTEST = Duration.ofDays(1);
    public static final Duration LONGEST = Duration.ofDays(30);
    public static final Duration FIRST = Duration.ofDays(7);

    private SearchPeriod() {}

    /** @param lastSearch start of the source's last complete search; {@code null} when it has none */
    public static Duration since(@Nullable Instant lastSearch, Instant now) {
        Objects.requireNonNull(now, "now");
        return lastSearch == null ? FIRST : clamp(Duration.between(lastSearch, now));
    }

    private static Duration clamp(Duration elapsed) {
        if (elapsed.compareTo(SHORTEST) < 0) {
            return SHORTEST;
        }
        return elapsed.compareTo(LONGEST) > 0 ? LONGEST : elapsed;
    }
}
