package io.github.akolpako.jobscrawler.domain.shared;

/** Who changed a vacancy. */
public enum Actor {
    SYSTEM,
    AGENT,
    /** The server's own evaluation run, through a model of the user's key. */
    BUILT_IN,
    USER
}
