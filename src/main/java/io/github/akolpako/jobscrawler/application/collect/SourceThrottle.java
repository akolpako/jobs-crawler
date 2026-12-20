package io.github.akolpako.jobscrawler.application.collect;

import io.github.akolpako.jobscrawler.application.port.out.collect.RequestBudget;
import io.github.akolpako.jobscrawler.application.shared.PipelineClock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * What one run knows about its source: the part of the daily request budget it has reserved and not
 * spent yet, and when its last request ended. One per run, used by the run's thread only: nothing outlives the run,
 * so the server keeps no state between calls.
 *
 * <p>Requests are reserved in batches of {@link #BATCH}, and an attempt is spent once it is sent. What is left of a
 * batch is given back at the end of the run, or when the day or the limit changes, to the day it was reserved on. When the last request of an earlier run ended is not known, so the
 * first request of a run waits the whole pause.
 */
final class SourceThrottle {

    static final int BATCH = 10;

    private static final Logger log = LoggerFactory.getLogger(SourceThrottle.class);

    private final String source;
    private final RequestBudget budget;
    private final PipelineClock clock;
    private final ZoneId zone;
    private @Nullable LocalDate day;
    private int limit;
    private int left;
    private @Nullable Instant lastRequestEnd;

    /** @param zone the zone of the pipeline when the run starts: its midnight starts a day of the budget */
    SourceThrottle(String source, RequestBudget budget, PipelineClock clock, ZoneId zone) {
        this.source = source;
        this.budget = budget;
        this.clock = clock;
        this.zone = zone;
    }

    /**
     * Makes sure the budget holds one request for the next attempt; {@link #requestEnded} spends it.
     *
     * @param limit the source's current {@code requestsPerDay}
     * @throws RequestBudgetExhaustedException when the day's budget is spent
     */
    void take(int limit) {
        LocalDate today = LocalDate.ofInstant(clock.now(), zone);
        if (!today.equals(day) || limit != this.limit) {
            giveBack();
            day = today;
            this.limit = limit;
        }
        if (left == 0) {
            left = budget.reserve(source, today, BATCH, limit);
        }
        if (left == 0) {
            throw new RequestBudgetExhaustedException(source, today, limit);
        }
    }

    /**
     * Gives back what is reserved and not spent; a second call gives back nothing. A failed return is only logged: it
     * never fails the run, and what was held stays counted as spent.
     */
    void giveBack() {
        LocalDate reservedOn = day;
        int unused = left;
        left = 0;
        if (reservedOn == null || unused == 0) {
            return;
        }
        try {
            budget.giveBack(source, reservedOn, unused);
        } catch (RuntimeException e) {
            log.warn("Could not give back {} unsent requests of {} on {}", unused, source, reservedOn, e);
        }
    }

    /** What is left of {@code gap} since the last request ended; the whole gap before the first request of the run. */
    Duration rest(Duration gap) {
        Instant last = lastRequestEnd;
        if (last == null) {
            return gap;
        }
        Duration rest = gap.minus(Duration.between(last, clock.now()));
        return rest.isNegative() ? Duration.ZERO : rest;
    }

    /** Spends the request of the attempt just sent, whatever came of it. */
    void requestEnded() {
        left--;
        lastRequestEnd = clock.now();
    }
}
