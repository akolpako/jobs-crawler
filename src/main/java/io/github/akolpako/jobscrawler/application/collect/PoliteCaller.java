package io.github.akolpako.jobscrawler.application.collect;

import io.github.akolpako.jobscrawler.application.port.out.collect.SourceThrottledException;
import io.github.akolpako.jobscrawler.application.port.out.collect.SourceUnavailableException;
import io.github.akolpako.jobscrawler.application.shared.Sleeper;
import io.github.akolpako.jobscrawler.domain.config.SourceLimits;
import java.time.Duration;
import java.util.List;
import java.util.function.Supplier;
import java.util.random.RandomGenerator;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Sends the requests of one run to one source, one after another. Every attempt, retries included, first
 * takes a request from the source's daily budget, then waits until the pause with random jitter has passed since the
 * run's last request; the first request of the run waits the whole pause. When the source fails or times out, the request is
 * retried twice, with a growing delay on top of the pause. When the site shows its check instead of the answer, the
 * request is repeated twice after waits of its own, in place of the pause; a third check in a row goes up to the run.
 * There is no limit to the checks of one run: each request has its three attempts. A source is one host, so this is
 * the host's request queue.
 */
final class PoliteCaller {

    private static final Logger log = LoggerFactory.getLogger(PoliteCaller.class);

    /** Waited before the first and the second retry, on top of the usual pause. */
    static final List<Duration> RETRY_DELAYS = List.of(Duration.ofSeconds(5), Duration.ofSeconds(30));
    /** The pause grows by up to this share of itself at random. */
    static final double MAX_JITTER = 0.5;
    /**
     * Waited after the end of a refused attempt before the first and the second repeat, in place of the pause; each
     * grows at random like the pause.
     */
    static final List<Duration> THROTTLE_DELAYS = List.of(Duration.ofSeconds(15), Duration.ofSeconds(120));

    private final SourceThrottle throttle;
    private final Duration pause;
    private final int requestsPerDay;
    private final Sleeper sleeper;
    private final RandomGenerator random;
    private int requests;
    private int throttled;
    private int repeatsPassed;

    PoliteCaller(SourceThrottle throttle, SourceLimits limits, Sleeper sleeper, RandomGenerator random) {
        this.throttle = throttle;
        this.pause = limits.pause();
        this.requestsPerDay = limits.requestsPerDay();
        this.sleeper = sleeper;
        this.random = random;
    }

    /**
     * Sends one request, retrying it while the source is unavailable and repeating it while the site shows its check.
     *
     * @throws SourceUnavailableException      when the last retry failed too
     * @throws SourceThrottledException        when the site showed its check on the last repeat too
     * @throws RequestBudgetExhaustedException when the daily budget runs out before an attempt
     * @throws CollectionInterruptedException  when the thread is interrupted while waiting
     */
    <T> T call(Supplier<T> request) {
        Duration gap = gap(Duration.ZERO);
        int retry = 0;
        int repeat = 0;
        while (true) {
            throttle.take(requestsPerDay);
            sleep(throttle.rest(gap));
            requests++;
            try {
                T answer = request.get();
                if (repeat > 0) {
                    repeatsPassed++;
                    log.info("Repeat {} of {} passed", repeat, THROTTLE_DELAYS.size());
                }
                return answer;
            } catch (SourceUnavailableException e) {
                if (retry == RETRY_DELAYS.size()) {
                    throw e;
                }
                gap = gap(RETRY_DELAYS.get(retry++));
            } catch (SourceThrottledException e) {
                gap = afterCheck(e, repeat++);
            } finally {
                throttle.requestEnded();
            }
        }
    }

    /** Requests sent so far, retries included. */
    int requests() {
        return requests;
    }

    /**
     * Counts the site's check on attempt {@code repeat} (0 for the first) and tells how long to wait before the next.
     *
     * @throws SourceThrottledException when it was the last repeat
     */
    private Duration afterCheck(SourceThrottledException e, int repeat) {
        if (repeat == 0) {
            throttled++;
        }
        if (repeat == THROTTLE_DELAYS.size()) {
            log.info("{}, refused {} times in a row, the run of the source stops", e.getMessage(), repeat + 1);
            throw e;
        }
        Duration wait = jittered(THROTTLE_DELAYS.get(repeat));
        log.info("{}, repeat {} of {} in {} s", e.getMessage(), repeat + 1, THROTTLE_DELAYS.size(), wait.toSeconds());
        return wait;
    }

    /** Requests whose first attempt the site answered with its check. */
    int throttled() {
        return throttled;
    }

    /** Repeats after the site's check that got the answer. */
    int repeatsPassed() {
        return repeatsPassed;
    }

    private Duration gap(Duration delay) {
        return jittered(pause).plus(delay);
    }

    private Duration jittered(Duration wait) {
        long jitterMs = Math.round(wait.toMillis() * MAX_JITTER * random.nextDouble());
        return wait.plusMillis(jitterMs);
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
