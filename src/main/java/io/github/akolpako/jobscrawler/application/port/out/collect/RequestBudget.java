package io.github.akolpako.jobscrawler.application.port.out.collect;

import java.time.LocalDate;

/**
 * The daily request budget of every source, shared by all runs and kept across restarts. The server
 * reserves requests in batches, spends them from memory and gives back what a run did not send when it ends. What is
 * reserved counts as spent until it is given back, and for the rest of its day when nothing gives it back: a crash, a
 * lost run or a failed return.
 */
public interface RequestBudget {

    /**
     * Reserves up to {@code wanted} requests of {@code source} on {@code day}, atomically. A reservation never lowers
     * the reserved count of a day, only {@link #giveBack} and {@link #clear} do, and never takes it above the limit it
     * was reserved under.
     *
     * @param day    the day of the pipeline (a day of {@code PipelineCalendar})
     * @param wanted requests asked for, at least 1
     * @param limit  the source's {@code requestsPerDay}, at least 1
     * @return requests granted, from 0 to {@code wanted}: fewer than {@code wanted} when less is left, 0 when the day's
     *         budget is spent or {@code limit} is below what is reserved already
     */
    int reserve(String source, LocalDate day, int wanted, int limit);

    /**
     * Lowers the requests of {@code source} reserved on {@code day} by {@code unused}, atomically and never below 0;
     * writes nothing when nothing was reserved.
     *
     * @param day    the day the requests were reserved on
     * @param unused requests reserved and not sent, at least 1
     */
    void giveBack(String source, LocalDate day, int unused);

    /** Requests of {@code source} reserved on {@code day}, spent or not; 0 when nothing was reserved. */
    int reserved(String source, LocalDate day);

    /**
     * Sets the requests of {@code source} reserved on {@code day} to 0, for a reset of its limits by hand; writes
     * nothing when none were reserved.
     */
    void clear(String source, LocalDate day);
}
