package io.github.akolpako.jobscrawler.application.port.out.vacancy;

import java.time.Instant;
import java.util.Objects;

/**
 * The agent's text of the {@code other} mark of one vacancy.
 *
 * @param evaluatedAt the last change of the vacancy's evaluation
 */
public record OtherMark(String text, Instant evaluatedAt) {

    public OtherMark {
        Objects.requireNonNull(text, "text");
        Objects.requireNonNull(evaluatedAt, "evaluatedAt");
    }
}
