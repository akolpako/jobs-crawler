package io.github.akolpako.jobscrawler.domain.config;

import io.github.akolpako.jobscrawler.domain.shared.InvalidValueException;
import java.time.Duration;

/**
 * Budgets of one source.
 *
 * @param pagesPerQuery      search result pages read per query and run
 * @param textsPerRun        vacancy pages requested per run: texts downloaded, and apart from them vacancies asked
 *                           whether they are still open
 * @param pauseMs            pause between two requests to the source's host, before random jitter
 * @param minIntervalMinutes least time between the starts of two runs that send requests to the source; a run asked
 *                           for earlier is skipped. {@code 0} turns the check off
 * @param requestsPerDay     requests sent to the source per day of the pipeline, over all runs and retries; at least
 *                           1, the budget cannot be turned off
 */
public record SourceLimits(
        int pagesPerQuery, int textsPerRun, long pauseMs, int minIntervalMinutes, int requestsPerDay) {

    /** For a stored config or a preset written before {@code minIntervalMinutes} existed. */
    public static final int DEFAULT_MIN_INTERVAL_MINUTES = 60;
    /** For a stored config or a preset written before {@code requestsPerDay} existed. */
    public static final int DEFAULT_REQUESTS_PER_DAY = 200;

    public SourceLimits {
        if (pagesPerQuery < 1 || textsPerRun < 1 || pauseMs < 0) {
            throw new InvalidValueException(
                    "pagesPerQuery and textsPerRun must be positive, pauseMs must not be negative");
        }
        if (minIntervalMinutes < 0) {
            throw new InvalidValueException("minIntervalMinutes must not be negative");
        }
        if (requestsPerDay < 1) {
            throw new InvalidValueException("requestsPerDay must be at least 1");
        }
    }

    public Duration minInterval() {
        return Duration.ofMinutes(minIntervalMinutes);
    }

    public Duration pause() {
        return Duration.ofMillis(pauseMs);
    }
}
