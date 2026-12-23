package io.github.akolpako.jobscrawler.domain.run;

import io.github.akolpako.jobscrawler.domain.config.SourceLimits;

/** Why a {@link Run} stopped short of everything it could have done. */
public enum RunMark {
    /** The text download budget ran out; the next run takes the rest. */
    LIMIT,
    /** A query hit its page budget before the last result page. */
    PAGE_CAP,
    /** The source refused the requests; it is skipped until the next run. */
    BLOCKED,
    /**
     * The site showed its check on every attempt of one request; the rest waits for the next run, which the check does
     * not hold off. What the run stored stays, the run ends ok.
     */
    THROTTLED,
    /**
     * The run sent no request: the source has no adapter, its previous run started less than
     * {@link SourceLimits#minIntervalMinutes()} ago, its daily budget was spent from the start, it has nothing to ask
     * for, or the collection could not be started. Such a run does not hold off the next one.
     */
    SKIPPED,
    /**
     * The daily request budget ({@link SourceLimits#requestsPerDay()}) ran out; the source waits until the next day.
     * What the run stored stays, the run ends ok.
     */
    BUDGET,
    /**
     * Every search came back without a card while the source's last two complete searches found some: the site has
     * likely changed its answer. The run ends ok, but does not count as a complete search, so the period of the
     * next one still reaches back to the last search that found cards.
     */
    EMPTY,
    /**
     * The user stopped the run of the built-in evaluation or the collection; what it evaluated or collected stays, the
     * run ends ok. A stopped collect run does not count as a complete search, so the period of the next one still
     * reaches back to the last complete search.
     */
    STOPPED
}
