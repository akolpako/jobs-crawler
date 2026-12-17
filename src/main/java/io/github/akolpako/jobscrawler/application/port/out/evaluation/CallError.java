package io.github.akolpako.jobscrawler.application.port.out.evaluation;

import java.util.Objects;

/**
 * Why the server did not take a vacancy of a call.
 *
 * @param problem English, as the model was told it
 */
public record CallError(String vacancyId, CallErrorKind kind, String problem) {

    public CallError {
        Objects.requireNonNull(vacancyId, "vacancyId");
        Objects.requireNonNull(kind, "kind");
        Objects.requireNonNull(problem, "problem");
    }
}
