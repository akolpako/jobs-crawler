package io.github.akolpako.jobscrawler.domain.run;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import org.jspecify.annotations.Nullable;

/**
 * When a source's next run may send requests, and what holds it until then. A run asked for earlier ends skipped
 * without a request; skipped runs do not move the moment.
 */
public sealed interface NextRun {

    /**
     * How much earlier than the moment a run is still allowed. A schedule firing exactly once per interval starts
     * each run a little later or earlier than the minute it fires on: the clocks of instances differ and the run
     * starts after the settings are read. Without the slack every other such run would be skipped.
     */
    Duration SLACK = Duration.ofSeconds(30);

    /** From when a run is allowed, the slack already taken off. */
    Instant at();

    /** {@code limits.minIntervalMinutes} since the start of the latest attempt after the last reset of limits. */
    record Interval(Instant at) implements NextRun {

        public Interval {
            Objects.requireNonNull(at, "at");
        }
    }

    /**
     * The pause after blocks in a row ends later than the interval, or at the same time.
     *
     * @param searchPage the search page of the latest block, see {@link BlockStreak#searchPage()}; {@code null}
     *                   when it was not a search or is not known
     */
    record Blocked(Instant at, int inARow, @Nullable Integer searchPage) implements NextRun {

        public Blocked {
            Objects.requireNonNull(at, "at");
            if (inARow < 1) {
                throw new IllegalArgumentException("A blocked source was blocked at least once: " + inARow);
            }
        }
    }

    /**
     * The later of the end of the interval and the end of the pause after blocks, or empty when a run may go now.
     * An interval of zero turns off only the interval, never the pause after blocks. A reset of the source's limits
     * by hand lifts both: attempts started before it count neither for the interval nor for the blocks in a row.
     *
     * @param minInterval      {@code limits.minIntervalMinutes}
     * @param lastAttemptStart the start of the latest collect run not skipped, failed and dry runs included;
     *                         {@code null} when there is none
     * @param lastReset        when the source's limits were last reset by hand; {@code null} when never
     * @param attempts         the latest collect runs, latest start first, as {@link BlockStreak#of} reads them
     */
    static Optional<NextRun> after(
            Duration minInterval,
            @Nullable Instant lastAttemptStart,
            @Nullable Instant lastReset,
            List<Run> attempts,
            Instant now) {
        Optional<NextRun> interval = Optional.ofNullable(lastAttemptStart)
                .filter(start -> !minInterval.isZero())
                .filter(start -> lastReset == null || start.isAfter(lastReset))
                .map(start -> new Interval(start.plus(minInterval).minus(SLACK)));
        Optional<NextRun> blocked = BlockStreak.of(attempts, lastReset)
                .map(streak -> new Blocked(streak.until().minus(SLACK), streak.inARow(), streak.searchPage()));
        Optional<NextRun> later = blocked.isPresent()
                        && (interval.isEmpty()
                                || !blocked.get().at().isBefore(interval.get().at()))
                ? blocked
                : interval;
        return later.filter(next -> now.isBefore(next.at()));
    }
}
