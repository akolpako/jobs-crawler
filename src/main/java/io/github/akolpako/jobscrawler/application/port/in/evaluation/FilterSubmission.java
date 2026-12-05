package io.github.akolpako.jobscrawler.application.port.in.evaluation;

import io.github.akolpako.jobscrawler.domain.evaluation.FilterVerdict;
import java.util.Objects;

/**
 * The hard filters' verdict on one vacancy of a batch.
 *
 * @param role the vacancy's role as the agent copied it, so that a verdict given under the wrong id is refused
 */
public record FilterSubmission(String vacancyId, String role, FilterVerdict verdict) {

    public FilterSubmission {
        Objects.requireNonNull(vacancyId, "vacancyId");
        Objects.requireNonNull(role, "role");
        Objects.requireNonNull(verdict, "verdict");
    }
}
