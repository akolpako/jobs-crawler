package io.github.akolpako.jobscrawler.adapter.in.rest.cv;

import io.github.akolpako.jobscrawler.adapter.in.rest.shared.ApiKeys;
import io.github.akolpako.jobscrawler.adapter.in.rest.shared.KeysOf;
import io.github.akolpako.jobscrawler.domain.cv.advice.AdvicePriority;
import io.github.akolpako.jobscrawler.domain.cv.advice.CvArea;
import io.github.akolpako.jobscrawler.domain.cv.advice.CvRecommendation;

/** @param cvQuote word for word from the CV; empty when it is about the CV as a whole */
record CvRecommendationBody(
        @KeysOf(CvArea.class) String area,
        @KeysOf(AdvicePriority.class) String priority,
        String cvQuote,
        String problem,
        String suggestion) {

    static CvRecommendationBody from(CvRecommendation recommendation) {
        return new CvRecommendationBody(
                ApiKeys.of(recommendation.area()),
                ApiKeys.of(recommendation.priority()),
                recommendation.cvQuote(),
                recommendation.problem(),
                recommendation.suggestion());
    }
}
