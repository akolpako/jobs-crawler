package io.github.akolpako.jobscrawler.domain.model;

/** What the provider said to a key when the server last asked it for its models. */
public enum KeyCheckOutcome {
    ACCEPTED,
    REJECTED,
    UNREACHABLE
}
