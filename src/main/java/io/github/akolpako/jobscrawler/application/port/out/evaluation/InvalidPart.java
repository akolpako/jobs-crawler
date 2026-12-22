package io.github.akolpako.jobscrawler.application.port.out.evaluation;

import java.util.Objects;

/**
 * The part of a model's answer on one vacancy, place or claim that is not in the shape asked for; the rest of the answer
 * stands.
 *
 * @param id      of the vacancy or the claim, or the key of the spelling of the place
 * @param problem English, what is wrong, naming the vacancy, the place or the claim
 */
public record InvalidPart(String id, String problem) {

    public InvalidPart {
        Objects.requireNonNull(id, "id");
        Objects.requireNonNull(problem, "problem");
    }
}
