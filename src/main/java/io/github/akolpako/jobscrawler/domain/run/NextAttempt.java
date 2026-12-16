package io.github.akolpako.jobscrawler.domain.run;

import java.time.Duration;
import java.time.Instant;
import java.util.Objects;
import org.jspecify.annotations.Nullable;

/**
 * The attempt a collection run sends next and why it waits for it.
 *
 * @param at      when the attempt is sent
 * @param target  what the request names, as {@link SourceRequest#target()}
 * @param search  {@code null} when the request is not a search
 * @param attempt the attempt of the same request, counted from 1
 */
public record NextAttempt(
        WaitReason reason,
        Instant at,
        RequestEndpoint endpoint,
        String target,
        @Nullable RequestSearch search,
        int attempt) {

    public NextAttempt {
        Objects.requireNonNull(reason, "reason");
        Objects.requireNonNull(at, "at");
        Objects.requireNonNull(endpoint, "endpoint");
        Objects.requireNonNull(target, "target");
        if (attempt < 1) {
            throw new IllegalArgumentException("attempt must be positive: " + attempt);
        }
    }

    /** Seconds from {@code now} until the attempt, a part of one counted whole; 0 once its time has come. */
    public long secondsLeft(Instant now) {
        return Math.max(0, Math.ceilDiv(Duration.between(now, at).toMillis(), 1000L));
    }
}
