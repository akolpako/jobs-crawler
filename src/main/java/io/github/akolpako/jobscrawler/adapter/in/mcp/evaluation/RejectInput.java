package io.github.akolpako.jobscrawler.adapter.in.mcp.evaluation;

import com.fasterxml.jackson.annotation.JsonPropertyDescription;
import io.github.akolpako.jobscrawler.domain.evaluation.RatingRejection;
import java.util.Objects;

/**
 * @param criterion the key of the hard rule that fails
 * @param quote     the phrase that shows it, word for word
 */
record RejectInput(
        @JsonPropertyDescription("The key of the hard rule that fails")
        String criterion,

        @JsonPropertyDescription("The sentence that shows it, copied character for character from the text, "
                + "the role, the city or the company. When the rule fails by what a list leaves out, the "
                + "line with the list")
        String quote) {

    RatingRejection toDomain() {
        return new RatingRejection(
                Objects.requireNonNull(criterion, "criterion"), Objects.requireNonNull(quote, "quote"));
    }
}
