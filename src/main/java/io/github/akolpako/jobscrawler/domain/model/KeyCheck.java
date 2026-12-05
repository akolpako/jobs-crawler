package io.github.akolpako.jobscrawler.domain.model;

import java.time.Instant;
import java.util.Objects;

/** The last time the server asked the provider about a key, and the answer. */
public record KeyCheck(Instant at, KeyCheckOutcome outcome) {

    public KeyCheck {
        Objects.requireNonNull(at, "at");
        Objects.requireNonNull(outcome, "outcome");
    }
}
