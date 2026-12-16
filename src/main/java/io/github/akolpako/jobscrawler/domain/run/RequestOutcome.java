package io.github.akolpako.jobscrawler.domain.run;

/** How the site answered one attempt of a request. */
public enum RequestOutcome {
    /** The answer asked for. */
    OK,
    /** The site's check instead of the answer: the same request is repeated after a wait. */
    THROTTLED,
    /** A refusal of automated access short of the check. */
    BLOCKED,
    /** The site no longer has the posting. */
    GONE,
    /** The site failed or did not answer in time. */
    UNAVAILABLE,
    /** Any other answer the request cannot use. */
    ERROR;

    /** Whether the site refused to answer an automated request. */
    public boolean isRefusal() {
        return this == THROTTLED || this == BLOCKED;
    }
}
