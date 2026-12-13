package io.github.akolpako.jobscrawler.adapter.in.mcp.evaluation;

import com.fasterxml.jackson.annotation.JsonPropertyDescription;
import io.github.akolpako.jobscrawler.domain.evaluation.RatingRejection;
import java.util.Objects;
import org.jspecify.annotations.Nullable;

/**
 * @param criterion the key of the hard rule that fails
 * @param quote     the phrase that shows it, word for word
 * @param found     what the vacancy shows for the rule, in up to three words; {@code null} when not given
 */
record RejectInput(
        @JsonPropertyDescription("The key of the hard rule that fails")
        String criterion,

        @JsonPropertyDescription("The sentence that shows it, copied character for character from the text, "
                + "the role, the city or the company")
        String quote,

        @JsonPropertyDescription(
                "In up to three words in language, at most 30 characters, what the vacancy shows for this rule, e.g. "
                        + "German required; product and tech names as written")
        @Nullable
        String found) {

    RatingRejection toDomain() {
        return new RatingRejection(
                Objects.requireNonNull(criterion, "criterion"), Objects.requireNonNull(quote, "quote"), found);
    }
}
