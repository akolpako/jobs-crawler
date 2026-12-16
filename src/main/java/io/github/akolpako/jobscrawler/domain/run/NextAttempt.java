package io.github.akolpako.jobscrawler.domain.run;

import java.time.Duration;
import java.time.Instant;
import java.util.Objects;
import org.jspecify.annotations.Nullable;

/**
 * The attempt a collection run sends next and why it waits for it.
 *
 * @param at      when the attempt is sent
 * @param pause   the whole wait for it, from the moment it began, the random addition included; {@code null} in a run
 *                stored before it was recorded
 * @param target  what the request names, as {@link SourceRequest#target()}
 * @param search  {@code null} when the request is not a search
 * @param attempt the attempt of the same request, counted from 1
 */
public record NextAttempt(
        WaitReason reason,
        Instant at,
        @Nullable Duration pause,
        RequestEndpoint endpoint,
        String target,
        @Nullable RequestSearch search,
        int attempt) {

    public NextAttempt {
        Objects.requireNonNull(reason, "reason");
        Objects.requireNonNull(at, "at");
        Objects.requireNonNull(endpoint, "endpoint");
        Objects.requireNonNull(target, "target");
        if (pause != null && pause.isNegative()) {
            throw new IllegalArgumentException("pause must not be negative: " + pause);
        }
        if (attempt < 1) {
            throw new IllegalArgumentException("attempt must be positive: " + attempt);
        }
    }

    /**
     * Seconds from {@code now} until the attempt, a part of one counted whole; 0 once its time has come. Never more than
     * {@link #pauseSeconds()}, although {@code now} may come from a clock behind the one that set {@link #at}.
     */
    public long secondsLeft(Instant now) {
        long left = Math.max(0, seconds(Duration.between(now, at)));
        Long whole = pauseSeconds();
        return whole == null ? left : Math.min(left, whole);
    }

    /** The {@link #pause} in seconds, a part of one counted whole; {@code null} when it was not recorded. */
    public @Nullable Long pauseSeconds() {
        Duration whole = pause;
        return whole == null ? null : seconds(whole);
    }

    private static long seconds(Duration duration) {
        return Math.ceilDiv(duration.toMillis(), 1000L);
    }
}
