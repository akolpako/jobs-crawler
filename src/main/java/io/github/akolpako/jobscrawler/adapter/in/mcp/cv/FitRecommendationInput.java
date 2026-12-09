package io.github.akolpako.jobscrawler.adapter.in.mcp.cv;

import com.fasterxml.jackson.annotation.JsonPropertyDescription;
import io.github.akolpako.jobscrawler.adapter.in.mcp.shared.McpKeys;
import io.github.akolpako.jobscrawler.domain.cv.advice.AdvicePriority;
import io.github.akolpako.jobscrawler.domain.cv.advice.FitKind;
import io.github.akolpako.jobscrawler.domain.cv.advice.FitRecommendation;

/** A recommendation for a vacancy, in the shape of {@code submit_cv_fit} the server's own call answers with. */
record FitRecommendationInput(
        @JsonPropertyDescription("What it asks of the CV: emphasize, reorder, rephrase, add_if_true or cut; "
                + "add_if_true asks about experience the CV does not show")
        String kind,

        @JsonPropertyDescription("How much it matters: high, medium or low")
        String priority,

        @JsonPropertyDescription("The requirement of the vacancy, copied word for word, at most 200 characters")
        String vacancyQuote,

        @JsonPropertyDescription("The line of the CV it is about, copied word for word, at most 200 characters; "
                + "empty only with add_if_true")
        String cvQuote,

        @JsonPropertyDescription("What to do, in the main language, at most 500 characters; no number the CV or "
                + "the vacancy does not have")
        String suggestion) {

    FitRecommendation toDomain() {
        return new FitRecommendation(
                McpKeys.parse(FitKind.class, CvRecommendationInput.given(kind), "kind"),
                McpKeys.parse(AdvicePriority.class, CvRecommendationInput.given(priority), "priority"),
                CvRecommendationInput.given(vacancyQuote),
                CvRecommendationInput.given(cvQuote),
                CvRecommendationInput.given(suggestion));
    }
}
