package io.github.akolpako.jobscrawler.application.port.out.collect;

import java.time.LocalDate;

/**
 * The daily request budget of every source, shared by all runs and kept across restarts. The server
 * reserves requests in batches and spends them from memory; what is reserved counts as spent, whether it was sent or
 * not.
 */
public interface RequestBudget {

    /**
     * Reserves up to {@code wanted} requests of {@code source} on {@code day}, atomically. The reserved count of a day
     * never goes down, except by {@link #clear}, and never goes above the limit it was reserved under.
     *
     * @param day    the day of the pipeline (a day of {@code PipelineCalendar})
     * @param wanted requests asked for, at least 1
     * @param limit  the source's {@code requestsPerDay}, at least 1
     * @return requests granted, from 0 to {@code wanted}: fewer than {@code wanted} when less is left, 0 when the day's
     *         budget is spent or {@code limit} is below what is reserved already
     */
    int reserve(String source, LocalDate day, int wanted, int limit);

    /** Requests of {@code source} reserved on {@code day}, spent or not; 0 when nothing was reserved. */
    int reserved(String source, LocalDate day);

    /**
     * Sets the requests of {@code source} reserved on {@code day} to 0, for a reset of its limits by hand; writes
     * nothing when none were reserved.
     */
    void clear(String source, LocalDate day);
}
