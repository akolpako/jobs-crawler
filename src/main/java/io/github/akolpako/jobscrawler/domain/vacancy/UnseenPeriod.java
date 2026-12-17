package io.github.akolpako.jobscrawler.domain.vacancy;

import java.time.Duration;
import java.time.Instant;
import java.util.List;

/**
 * How long a source has not shown a posting, counted in its searching time only: a source that is not run, or whose
 * searches the site stops, does not close the vacancies waiting for their text at once. A search stopped at its page
 * cap counts, so a posting past the cap may become unseen.
 *
 * <p>Each complete search after the posting was last seen counts the time since the search before it, or since the
 * posting was last seen, but at most {@link #MOST_PER_SEARCH}. A posting is unseen when the counted time reaches
 * {@link #DAYS} days.
 */
public final class UnseenPeriod {

    /** The days of searching after which a posting not shown is unseen. */
    public static final int DAYS = 30;

    /** The most one search counts: a source run every day counts the days, one run after a pause counts three. */
    public static final Duration MOST_PER_SEARCH = Duration.ofDays(3);

    private static final Duration LIMIT = Duration.ofDays(DAYS);

    private UnseenPeriod() {}

    /** The earliest {@code lastSeenAt} that may be unseen at {@code now}: no posting seen later is. */
    public static Instant seenBefore(Instant now) {
        return now.minus(LIMIT);
    }

    /**
     * Whether a posting last seen at {@code lastSeenAt} is unseen.
     *
     * @param searches when the complete searches of its source after {@code lastSeenAt} started, earliest first
     */
    public static boolean unseen(Instant lastSeenAt, List<Instant> searches) {
        Duration counted = Duration.ZERO;
        Instant previous = lastSeenAt;
        for (Instant search : searches) {
            Duration gap = Duration.between(previous, search);
            counted = counted.plus(gap.compareTo(MOST_PER_SEARCH) > 0 ? MOST_PER_SEARCH : gap);
            previous = search;
        }
        return counted.compareTo(LIMIT) >= 0;
    }
}
