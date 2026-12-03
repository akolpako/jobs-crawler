package io.github.akolpako.jobscrawler.domain.vacancy;

import io.github.akolpako.jobscrawler.domain.shared.Texts;
import java.time.Instant;
import java.util.Objects;

/**
 * A note the user left on a vacancy: why it was taken or turned down, what to ask at the interview.
 *
 * @param at when the note was written
 */
public record DecisionNote(Instant at, String text) {

    public DecisionNote {
        Objects.requireNonNull(at, "at");
        Texts.requireNonBlank(text, "text");
    }
}
