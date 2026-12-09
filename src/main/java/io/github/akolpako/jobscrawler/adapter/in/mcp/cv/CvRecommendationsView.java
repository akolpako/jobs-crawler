package io.github.akolpako.jobscrawler.adapter.in.mcp.cv;

import io.github.akolpako.jobscrawler.adapter.in.mcp.shared.McpKeys;
import io.github.akolpako.jobscrawler.domain.cv.advice.CvReview;
import java.time.Instant;
import java.util.List;

/** Stored general recommendations: who wrote them, with which model, and when. */
record CvRecommendationsView(Instant at, String by, String model, List<CvRecommendationView> recommendations) {

    static CvRecommendationsView from(CvReview review) {
        return new CvRecommendationsView(
                review.at(),
                McpKeys.of(review.by()),
                review.model(),
                review.recommendations().stream()
                        .map(CvRecommendationView::from)
                        .toList());
    }
}
