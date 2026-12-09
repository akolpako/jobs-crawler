package io.github.akolpako.jobscrawler.adapter.in.mcp.cv;

import io.github.akolpako.jobscrawler.adapter.in.mcp.shared.McpKeys;
import io.github.akolpako.jobscrawler.domain.cv.advice.FitRecommendation;

record FitRecommendationView(String kind, String priority, String vacancyQuote, String cvQuote, String suggestion) {

    static FitRecommendationView from(FitRecommendation recommendation) {
        return new FitRecommendationView(
                McpKeys.of(recommendation.kind()),
                McpKeys.of(recommendation.priority()),
                recommendation.vacancyQuote(),
                recommendation.cvQuote(),
                recommendation.suggestion());
    }
}
