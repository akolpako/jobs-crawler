package io.github.akolpako.jobscrawler.adapter.in.mcp.cv;

import io.github.akolpako.jobscrawler.adapter.in.mcp.shared.McpKeys;
import io.github.akolpako.jobscrawler.domain.cv.advice.CvRecommendation;

record CvRecommendationView(String area, String priority, String cvQuote, String problem, String suggestion) {

    static CvRecommendationView from(CvRecommendation recommendation) {
        return new CvRecommendationView(
                McpKeys.of(recommendation.area()),
                McpKeys.of(recommendation.priority()),
                recommendation.cvQuote(),
                recommendation.problem(),
                recommendation.suggestion());
    }
}
