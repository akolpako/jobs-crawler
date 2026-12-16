package io.github.akolpako.jobscrawler.domain.run;

/** Why a collection run waits before its next attempt. */
public enum WaitReason {
    /** The pause between two requests to the site. */
    PAUSE,
    /** The site failed or did not answer in time: the same request is repeated. */
    UNAVAILABLE,
    /** The site showed its check: the same request is repeated. */
    THROTTLED
}
