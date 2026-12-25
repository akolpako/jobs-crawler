package io.github.akolpako.jobscrawler.adapter.out.model.http;

import io.github.akolpako.jobscrawler.application.shared.Sleeper;
import java.time.Duration;

/**
 * How a call waits before another attempt.
 *
 * @param poll how often a pause asks whether the caller gave the call up
 */
public record Pauses(Sleeper sleeper, Duration poll) {

    public static final Duration POLL = Duration.ofSeconds(1);

    public Pauses(Sleeper sleeper) {
        this(sleeper, POLL);
    }
}
