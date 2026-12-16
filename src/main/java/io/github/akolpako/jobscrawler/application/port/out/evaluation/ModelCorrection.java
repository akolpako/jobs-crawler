package io.github.akolpako.jobscrawler.application.port.out.evaluation;

import java.util.Objects;
import org.jspecify.annotations.Nullable;

/**
 * An earlier answer of the model in the same call and why it was not taken, handed back for the model to correct.
 *
 * @param answer  the answer as the model gave it, opaque to the application
 * @param problem English: the refusal of the server or what was wrong with the shape of the answer
 * @param only    English: what alone the model is to answer again, such as {@code the vacancies [v1]}, when the server
 *                kept the rest; {@code null} when it is to give the whole answer again
 */
public record ModelCorrection(
        String answer, String problem, @Nullable String only) {

    public ModelCorrection {
        Objects.requireNonNull(answer, "answer");
        Objects.requireNonNull(problem, "problem");
    }

    /** A correction of the whole answer. */
    public ModelCorrection(String answer, String problem) {
        this(answer, problem, null);
    }
}
