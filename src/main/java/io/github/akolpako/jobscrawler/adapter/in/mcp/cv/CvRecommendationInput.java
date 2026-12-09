package io.github.akolpako.jobscrawler.adapter.in.mcp.cv;

import com.fasterxml.jackson.annotation.JsonPropertyDescription;
import io.github.akolpako.jobscrawler.adapter.in.mcp.shared.McpKeys;
import io.github.akolpako.jobscrawler.domain.cv.advice.AdvicePriority;
import io.github.akolpako.jobscrawler.domain.cv.advice.CvArea;
import io.github.akolpako.jobscrawler.domain.cv.advice.CvRecommendation;
import java.util.Objects;

/** A general recommendation, in the shape of {@code submit_cv_review} the server's own call answers with. */
record CvRecommendationInput(
        @JsonPropertyDescription("The part of the CV it is about: headline, summary, experience, skills, education, "
                + "layout, language or other")
        String area,

        @JsonPropertyDescription("How much it matters: high, medium or low")
        String priority,

        @JsonPropertyDescription("The line of the CV it is about, copied word for word, at most 200 characters; "
                + "empty when it is about the CV as a whole")
        String cvQuote,

        @JsonPropertyDescription("What is wrong, in the main language, at most 300 characters")
        String problem,

        @JsonPropertyDescription(
                "What to do, in the main language, at most 500 characters; no number the CV does " + "not have")
        String suggestion) {

    CvRecommendation toDomain() {
        return new CvRecommendation(
                McpKeys.parse(CvArea.class, given(area), "area"),
                McpKeys.parse(AdvicePriority.class, given(priority), "priority"),
                given(cvQuote),
                given(problem),
                given(suggestion));
    }

    /** A field the agent left out reads empty, so the checks name it. */
    static String given(String value) {
        return Objects.requireNonNullElse(value, "");
    }
}
