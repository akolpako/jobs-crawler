package io.github.akolpako.jobscrawler.adapter.in.mcp.cv;

import io.github.akolpako.jobscrawler.adapter.in.mcp.shared.McpKeys;
import io.github.akolpako.jobscrawler.domain.cv.advice.CvFitAdvice;
import java.time.Instant;
import java.util.List;

/** Stored keywords and recommendations for a vacancy: who wrote them, with which model, and when. */
record CvFitAdviceView(
        String vacancyId,
        Instant at,
        String by,
        String model,
        List<FitKeywordView> keywords,
        List<FitRecommendationView> recommendations) {

    static CvFitAdviceView from(CvFitAdvice fit) {
        return new CvFitAdviceView(
                fit.vacancyId(),
                fit.at(),
                McpKeys.of(fit.by()),
                fit.model(),
                fit.keywords().stream().map(FitKeywordView::from).toList(),
                fit.recommendations().stream().map(FitRecommendationView::from).toList());
    }
}
