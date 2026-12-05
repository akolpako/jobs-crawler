package io.github.akolpako.jobscrawler.application.port.out.evaluation;

import java.util.Objects;

/**
 * An earlier answer of the model in the same call and why it was not taken, handed back for the model to correct.
 *
 * @param answer  the answer as the model gave it, opaque to the application
 * @param problem English: the refusal of the server or what was wrong with the shape of the answer
 */
public record ModelCorrection(String answer, String problem) {

    public ModelCorrection {
        Objects.requireNonNull(answer, "answer");
        Objects.requireNonNull(problem, "problem");
    }
}
