package io.github.akolpako.jobscrawler.domain.cv.advice;

import java.util.Objects;

/**
 * A recommendation on the CV for one vacancy.
 *
 * @param vacancyQuote the requirement of the vacancy, word for word
 * @param cvQuote      the line of the CV it is about, word for word; empty only for {@link FitKind#ADD_IF_TRUE}
 */
public record FitRecommendation(
        FitKind kind, AdvicePriority priority, String vacancyQuote, String cvQuote, String suggestion) {

    public FitRecommendation {
        Objects.requireNonNull(kind, "kind");
        Objects.requireNonNull(priority, "priority");
        Objects.requireNonNull(vacancyQuote, "vacancyQuote");
        Objects.requireNonNull(cvQuote, "cvQuote");
        Objects.requireNonNull(suggestion, "suggestion");
    }
}
