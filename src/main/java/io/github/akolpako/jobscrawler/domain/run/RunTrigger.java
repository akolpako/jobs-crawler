package io.github.akolpako.jobscrawler.domain.run;

/** What started a collection. */
public enum RunTrigger {
    /** The collection schedule. */
    SCHEDULE,
    /** The user in the UI, or a run stored before triggers existed. */
    MANUAL,
    /** The server on start, after it was down for longer than a day. */
    STARTUP,
    /** The agent through {@code collect_run}. */
    AGENT,
    /** A new CV the user uploaded: its general recommendations start by themselves. */
    UPLOAD
}
