package io.github.akolpako.jobscrawler.application.collect;

import io.github.akolpako.jobscrawler.application.port.out.collect.SourceUnavailableException;
import io.github.akolpako.jobscrawler.application.shared.Sleeper;
import io.github.akolpako.jobscrawler.domain.config.SourceLimits;
import java.time.Duration;
import java.util.List;
import java.util.function.Supplier;
import java.util.random.RandomGenerator;

/**
 * Sends the requests of one run to one source, one after another. Every attempt, retries included, first
 * takes a request from the source's daily budget, then waits until the pause with random jitter has passed since the
 * run's last request; the first request of the run waits the whole pause. When the source fails or times out, the request is
 * retried twice, with a growing delay on top of the pause. A source is one host, so this is the host's request queue.
 */
final class PoliteCaller {

    /** Waited before the first and the second retry, on top of the usual pause. */
    static final List<Duration> RETRY_DELAYS = List.of(Duration.ofSeconds(5), Duration.ofSeconds(30));
    /** The pause grows by up to this share of itself at random. */
    static final double MAX_JITTER = 0.5;

    private final SourceThrottle throttle;
    private final Duration pause;
    private final int requestsPerDay;
    private final Sleeper sleeper;
    private final RandomGenerator random;
    private int requests;

    PoliteCaller(SourceThrottle throttle, SourceLimits limits, Sleeper sleeper, RandomGenerator random) {
        this.throttle = throttle;
        this.pause = limits.pause();
        this.requestsPerDay = limits.requestsPerDay();
        this.sleeper = sleeper;
        this.random = random;
    }

    /**
     * Sends one request, retrying it while the source is unavailable.
     *
     * @throws SourceUnavailableException      when the last retry failed too
     * @throws RequestBudgetExhaustedException when the daily budget runs out before an attempt
     * @throws CollectionInterruptedException  when the thread is interrupted while waiting
     */
    <T> T call(Supplier<T> request) {
        Duration delay = Duration.ZERO;
        for (int retry = 0; ; retry++) {
            throttle.take(requestsPerDay);
            sleep(throttle.rest(gap(delay)));
            requests++;
            try {
                return request.get();
            } catch (SourceUnavailableException e) {
                if (retry == RETRY_DELAYS.size()) {
                    throw e;
                }
                delay = RETRY_DELAYS.get(retry);
            } finally {
                throttle.requestEnded();
            }
        }
    }

    /** Requests sent so far, retries included. */
    int requests() {
        return requests;
    }

    private Duration gap(Duration delay) {
        long jitterMs = Math.round(pause.toMillis() * MAX_JITTER * random.nextDouble());
        return pause.plusMillis(jitterMs).plus(delay);
    }

    private void sleep(Duration duration) {
        if (duration.isZero()) {
            return;
        }
        try {
            sleeper.sleep(duration);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new CollectionInterruptedException(e);
        }
    }

    /** The collection thread was interrupted, normally because the server is stopping. */
    static final class CollectionInterruptedException extends RuntimeException {

        CollectionInterruptedException(InterruptedException cause) {
            super("Interrupted while waiting for the next request", cause);
        }
    }
}
