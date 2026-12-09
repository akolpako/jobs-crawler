package io.github.akolpako.jobscrawler.adapter.in.rest.cv;

import io.github.akolpako.jobscrawler.adapter.in.rest.shared.ApiKeys;
import io.github.akolpako.jobscrawler.adapter.in.rest.shared.KeysOf;
import io.github.akolpako.jobscrawler.domain.cv.advice.AdvicePriority;
import io.github.akolpako.jobscrawler.domain.cv.advice.FitKind;
import io.github.akolpako.jobscrawler.domain.cv.advice.FitRecommendation;

/** @param cvQuote word for word from the CV; empty only with {@code add_if_true} */
record FitRecommendationBody(
        @KeysOf(FitKind.class) String kind,
        @KeysOf(AdvicePriority.class) String priority,
        String vacancyQuote,
        String cvQuote,
        String suggestion) {

    static FitRecommendationBody from(FitRecommendation recommendation) {
        return new FitRecommendationBody(
                ApiKeys.of(recommendation.kind()),
                ApiKeys.of(recommendation.priority()),
                recommendation.vacancyQuote(),
                recommendation.cvQuote(),
                recommendation.suggestion());
    }
}
