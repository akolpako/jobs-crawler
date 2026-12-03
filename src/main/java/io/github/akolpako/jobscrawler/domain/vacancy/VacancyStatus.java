package io.github.akolpako.jobscrawler.domain.vacancy;

/** Where a vacancy is in the pipeline. */
public enum VacancyStatus {
    /** Card saved, text not downloaded yet. */
    DISCOVERED,
    /** Rejected by the title rules; comes back when the rules change. */
    TITLE_REJECTED,
    /** Text downloaded, waiting for the hard filters. */
    FETCHED,
    /** Passed the hard filters, waiting for the rating. */
    PASSED,
    /** Rejected by a hard filter or because the company is blocked. */
    FILTERED,
    /** Rated, waiting for the user's decision. */
    NEW,
    /** The user wants to apply; the application is not prepared yet. */
    SHORTLISTED,
    /** The user turned the vacancy down, with a reason. */
    REJECTED,
    /** The skill is preparing the application: CV, letter, brief. */
    PREPARING,
    /** The application is ready to send. */
    PREPARED,
    /** The user sent the application. */
    APPLIED,
    /** The employer took the vacancy down. */
    CLOSED,
    /**
     * Merged into an earlier vacancy that is the same one: a posting of that vacancy, kept as a record of its own and
     * out of the review and the evaluation until the user splits it off.
     */
    MERGED
}
