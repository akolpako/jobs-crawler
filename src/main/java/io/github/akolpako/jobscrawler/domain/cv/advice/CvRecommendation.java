package io.github.akolpako.jobscrawler.domain.cv.advice;

import java.util.Objects;

/**
 * A general recommendation on the CV.
 *
 * @param cvQuote word for word from the CV; empty when it is about the CV as a whole
 */
public record CvRecommendation(
        CvArea area, AdvicePriority priority, String cvQuote, String problem, String suggestion) {

    public CvRecommendation {
        Objects.requireNonNull(area, "area");
        Objects.requireNonNull(priority, "priority");
        Objects.requireNonNull(cvQuote, "cvQuote");
        Objects.requireNonNull(problem, "problem");
        Objects.requireNonNull(suggestion, "suggestion");
    }
}
