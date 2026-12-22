package io.github.akolpako.jobscrawler.adapter.in.mcp.evaluation;

import com.fasterxml.jackson.annotation.JsonPropertyDescription;
import io.github.akolpako.jobscrawler.adapter.in.mcp.shared.McpRefusal;
import io.github.akolpako.jobscrawler.domain.evaluation.RatingRejection;
import io.github.akolpako.jobscrawler.domain.shared.InvalidValueException;
import io.github.akolpako.jobscrawler.domain.shared.Texts;
import java.util.stream.Stream;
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
                "In up to three words in the user's language, at most 30 characters, what the vacancy shows for this rule, e.g. "
                        + "German required; product and tech names as written")
        @Nullable
        String found) {

    /** Blank strings in every field are read as if {@code reject} were left out. */
    boolean isBlank() {
        return Stream.of(criterion, quote, found).allMatch(value -> Texts.blankToNull(value) == null);
    }

    RatingRejection toDomain(String vacancyId) {
        if (Texts.blankToNull(criterion) == null || Texts.blankToNull(quote) == null) {
            throw new InvalidValueException(
                    McpRefusal.REJECT_INCOMPLETE.with(vacancyId, McpRefusal.VERDICT_WHAT_TO_SEND.with()));
        }
        return new RatingRejection(criterion, quote, found);
    }
}
