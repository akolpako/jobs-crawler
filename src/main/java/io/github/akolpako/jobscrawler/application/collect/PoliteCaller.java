package io.github.akolpako.jobscrawler.application.collect;

import io.github.akolpako.jobscrawler.application.port.out.collect.SourceThrottledException;
import io.github.akolpako.jobscrawler.application.port.out.collect.SourceUnavailableException;
import io.github.akolpako.jobscrawler.application.shared.Sleeper;
import io.github.akolpako.jobscrawler.domain.config.SourceLimits;
import io.github.akolpako.jobscrawler.domain.run.WaitReason;
import java.time.Duration;
import java.util.List;
import java.util.random.RandomGenerator;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Sends the requests of one run to one source, one after another. Every attempt, retries included, first
 * needs a request from the source's daily budget, then waits until the pause with random jitter has passed since the
 * run's last request; the first request of the run waits the whole pause. When the source fails or times out, the request is
 * retried twice, with a growing delay on top of the pause. When the site shows its check instead of the answer, the
 * request is repeated after each of the {@link #THROTTLE_DELAYS}, in place of the pause; a check on the last repeat too
 * goes up to the run. There is no limit to the checks of one run: each request has its own attempts. A source is one
 * host, so this is the host's request queue.
 *
 * <p>Between the budget and the wait the record of the run is written with the attempt that follows, see
 * {@link CollectProgress#await}; a run closed by another instance ends there, before it sends anything. Every wait is cut
 * into {@link #SLICE slices}, so that a stop asked for by the user ends it soon.
 */
final class PoliteCaller {

    private static final Logger log = LoggerFactory.getLogger(PoliteCaller.class);

    /** Waited before the first and the second retry, on top of the usual pause. */
    static final List<Duration> RETRY_DELAYS = List.of(Duration.ofSeconds(5), Duration.ofSeconds(30));
    /** The pause grows by up to this share of itself at random. */
    static final double MAX_JITTER = 0.5;
    /**
     * Waited after the end of a refused attempt before each repeat, in place of the pause; each grows at random like
     * the pause. The waits stop growing because a longer one did not make an answer likelier.
     */
    static final List<Duration> THROTTLE_DELAYS = List.of(
            Duration.ofSeconds(15),
            Duration.ofSeconds(120),
            Duration.ofSeconds(120),
            Duration.ofSeconds(120),
            Duration.ofSeconds(120));

    /** The longest sleep without looking whether the user asked the collection to stop. */
    static final Duration SLICE = Duration.ofSeconds(2);

    private final SourceThrottle throttle;
    private final Duration pause;
    private final int requestsPerDay;
    private final Sleeper sleeper;
    private final RandomGenerator random;
    private final CollectProgress progress;

    /** @param progress the record of the run, which keeps every attempt */
    PoliteCaller(
            SourceThrottle throttle,
            SourceLimits limits,
            Sleeper sleeper,
            RandomGenerator random,
            CollectProgress progress) {
        this.throttle = throttle;
        this.pause = limits.pause();
        this.requestsPerDay = limits.requestsPerDay();
        this.sleeper = sleeper;
        this.random = random;
        this.progress = progress;
    }

    /**
     * Sends one request, retrying it while the source is unavailable and repeating it while the site shows its check.
     *
     * @throws SourceUnavailableException      when the last retry failed too
     * @throws SourceThrottledException        when the site showed its check on the last repeat too
     * @throws RequestBudgetExhaustedException when the daily budget runs out before an attempt
     * @throws CollectionInterruptedException  when the thread is interrupted while waiting
     * @throws LostCollectRun                  when another instance closed the run before an attempt
     * @throws CollectionStoppedException      when the user asked the collection to stop before an attempt
     */
    <T> T call(SiteRequest<T> request) {
        Duration gap = gap(Duration.ZERO);
        WaitReason reason = WaitReason.PAUSE;
        int retry = 0;
        int repeat = 0;
        while (true) {
            throttle.take(requestsPerDay);
            int attempt = 1 + retry + repeat;
            progress.await(request, attempt, reason, throttle.rest(gap));
            // Asked again: the write took a part of the pause.
            sleep(throttle.rest(gap));
            try {
                T answer = progress.send(request, attempt);
                if (repeat > 0) {
                    log.info("Repeat {} of {} passed", repeat, THROTTLE_DELAYS.size());
                }
                return answer;
            } catch (SourceUnavailableException e) {
                if (retry == RETRY_DELAYS.size()) {
                    throw e;
                }
                gap = gap(RETRY_DELAYS.get(retry++));
                reason = WaitReason.UNAVAILABLE;
            } catch (SourceThrottledException e) {
                gap = afterCheck(e, repeat++);
                reason = WaitReason.THROTTLED;
            } finally {
                throttle.requestEnded();
            }
        }
    }

    /** Gives the daily budget back what the run reserved and did not send; called when the run ends. */
    void giveBackUnsent() {
        throttle.giveBack();
    }

    /**
     * Tells, after the site's check on attempt {@code repeat} (0 for the first), how long to wait before the next.
     *
     * @throws SourceThrottledException when it was the last repeat
     */
    private Duration afterCheck(SourceThrottledException e, int repeat) {
        if (repeat == THROTTLE_DELAYS.size()) {
            log.info("{}, refused {} times in a row, the run of the source stops", e.getMessage(), repeat + 1);
            throw e;
        }
        Duration wait = jittered(THROTTLE_DELAYS.get(repeat));
        log.info("{}, repeat {} of {} in {} s", e.getMessage(), repeat + 1, THROTTLE_DELAYS.size(), wait.toSeconds());
        return wait;
    }

    private Duration gap(Duration delay) {
        return jittered(pause).plus(delay);
    }

    private Duration jittered(Duration wait) {
        long jitterMs = Math.round(wait.toMillis() * MAX_JITTER * random.nextDouble());
        return wait.plusMillis(jitterMs);
    }

    private void sleep(Duration duration) {
        Duration left = duration;
        while (left.isPositive()) {
            Duration slice = left.compareTo(SLICE) > 0 ? SLICE : left;
            try {
                sleeper.sleep(slice);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                throw new CollectionInterruptedException(e);
            }
            left = left.minus(slice);
            progress.requireNotStopped();
        }
    }

    /** The collection thread was interrupted, normally because the server is stopping. */
    static final class CollectionInterruptedException extends RuntimeException {

        CollectionInterruptedException(InterruptedException cause) {
            super("Interrupted while waiting for the next request", cause);
        }
    }
}
