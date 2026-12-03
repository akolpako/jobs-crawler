package io.github.akolpako.jobscrawler.application.port.in.evaluation;

import io.github.akolpako.jobscrawler.domain.evaluation.FilterVerdict;
import java.util.Objects;

/** The hard filters' verdict on one vacancy of a batch. */
public record FilterSubmission(String vacancyId, FilterVerdict verdict) {

    public FilterSubmission {
        Objects.requireNonNull(vacancyId, "vacancyId");
        Objects.requireNonNull(verdict, "verdict");
    }
}
