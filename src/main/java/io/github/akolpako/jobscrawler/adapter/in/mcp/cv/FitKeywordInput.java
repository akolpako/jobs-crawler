package io.github.akolpako.jobscrawler.adapter.in.mcp.cv;

import com.fasterxml.jackson.annotation.JsonPropertyDescription;
import io.github.akolpako.jobscrawler.adapter.in.mcp.shared.McpKeys;
import io.github.akolpako.jobscrawler.domain.cv.advice.FitKeyword;
import io.github.akolpako.jobscrawler.domain.cv.advice.KeywordImportance;
import java.util.List;
import java.util.Objects;

/** A word the vacancy asks for, in the shape of {@code submit_cv_fit} the server's own call answers with. */
record FitKeywordInput(
        @JsonPropertyDescription("The word as the vacancy writes it, at most 40 characters")
        String term,

        @JsonPropertyDescription("At most 5 other spellings and synonyms")
        List<String> alsoAs,

        @JsonPropertyDescription("required when the vacancy demands it, preferred when it is a plus")
        String importance,

        @JsonPropertyDescription(
                "The line of the vacancy that asks for it, copied word for word, at most 200 " + "characters")
        String vacancyQuote) {

    FitKeyword toDomain() {
        return new FitKeyword(
                CvRecommendationInput.given(term),
                Objects.requireNonNullElse(alsoAs, List.<String>of()),
                McpKeys.parse(KeywordImportance.class, CvRecommendationInput.given(importance), "importance"),
                CvRecommendationInput.given(vacancyQuote));
    }
}
