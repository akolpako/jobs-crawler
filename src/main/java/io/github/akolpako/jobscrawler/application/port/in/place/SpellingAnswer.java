package io.github.akolpako.jobscrawler.application.port.in.place;

import java.util.Objects;

/** The agent's answer on a spelling of its batch. */
public record SpellingAnswer(String key, PlaceAnswer.OfAgent answer) {

    public SpellingAnswer {
        Objects.requireNonNull(key, "key");
        Objects.requireNonNull(answer, "answer");
    }
}
