package io.github.akolpako.jobscrawler.application.port.out.evaluation;

import java.util.Objects;

/**
 * The part of a model's answer on one vacancy that is not in the shape asked for; the rest of the answer stands.
 *
 * @param problem English, what is wrong, naming the vacancy
 */
public record InvalidPart(String vacancyId, String problem) {

    public InvalidPart {
        Objects.requireNonNull(vacancyId, "vacancyId");
        Objects.requireNonNull(problem, "problem");
    }
}
