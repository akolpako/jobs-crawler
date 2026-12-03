package io.github.akolpako.jobscrawler.adapter.in.mcp.vacancy;

import com.fasterxml.jackson.annotation.JsonPropertyDescription;
import io.github.akolpako.jobscrawler.adapter.in.mcp.shared.McpKeys;
import io.github.akolpako.jobscrawler.domain.shared.InvalidValueException;
import io.github.akolpako.jobscrawler.domain.vacancy.CvCheck;
import io.swagger.v3.oas.annotations.media.Schema;
import java.util.List;
import org.jspecify.annotations.Nullable;

/**
 * The check of a CV file as the agent reports it; the server stamps the time.
 *
 * @param extractability {@code null} with {@code keywords}
 * @param parseIssues    {@code null} counts as none
 * @param gaps           {@code null} counts as none
 */
@Schema(additionalProperties = Schema.AdditionalPropertiesValue.FALSE)
record CvCheckInput(
        @JsonPropertyDescription("resume_matcher when Resume-Matcher parsed the file, keywords for the skill's own "
                + "check of the words only")
        String method,

        @JsonPropertyDescription("Full path of the checked file: one of the files of kind cv")
        String file,

        @JsonPropertyDescription("full, partial or none, as Resume-Matcher says; only with resume_matcher") @Nullable
        String extractability,

        @JsonPropertyDescription("What the parser lost, one English sentence each, from its warn and fail checks; "
                + "at most 10 of 120 characters; only with resume_matcher")
        @Nullable
        List<String> parseIssues,

        @JsonPropertyDescription("Words of the vacancy the CV as built does not use, after the agreed list and "
                + "synonyms; at most 30 of 40 characters")
        @Nullable
        List<String> gaps) {

    CvCheck.Result toDomain() {
        List<String> issues = parseIssues;
        List<String> words = gaps == null ? List.of() : gaps;
        String parsed = extractability;
        return switch (McpKeys.parse(Method.class, method, "cvCheck.method")) {
            case RESUME_MATCHER -> {
                if (parsed == null) {
                    throw new InvalidValueException("cvCheck by resume_matcher needs extractability");
                }
                yield new CvCheck.Parsed(
                        file,
                        McpKeys.parse(CvCheck.Extractability.class, parsed, "cvCheck.extractability"),
                        issues == null ? List.of() : issues,
                        words);
            }
            case KEYWORDS -> {
                if (parsed != null || issues != null && !issues.isEmpty()) {
                    throw new InvalidValueException(
                            "cvCheck by keywords parses nothing: leave out extractability and parseIssues");
                }
                yield new CvCheck.WordsOnly(file, words);
            }
        };
    }

    private enum Method {
        RESUME_MATCHER,
        KEYWORDS
    }
}
