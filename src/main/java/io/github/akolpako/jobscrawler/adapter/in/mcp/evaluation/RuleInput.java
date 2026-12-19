package io.github.akolpako.jobscrawler.adapter.in.mcp.evaluation;

import com.fasterxml.jackson.annotation.JsonPropertyDescription;
import io.github.akolpako.jobscrawler.adapter.in.mcp.shared.McpRefusal;
import io.github.akolpako.jobscrawler.domain.evaluation.RuleBreach;
import io.github.akolpako.jobscrawler.domain.shared.InvalidValueException;
import org.jspecify.annotations.Nullable;

/**
 * @param criterion the key of a hard rule the vacancy fails
 * @param quote     the sentence that shows it, word for word; the verdict refuses a rule without one
 * @param found     what the vacancy shows for the rule, in up to three words; {@code null} when not given
 */
record RuleInput(
        @JsonPropertyDescription("The key of a hard rule whose fail the vacancy plainly shows") @Nullable
        String criterion,

        @JsonPropertyDescription("The sentence that shows this rule failing, word for word, from the text, the "
                + "role, the city or the company")
        @Nullable
        String quote,

        @JsonPropertyDescription(
                "In up to three words in the user's language, at most 30 characters, what the vacancy shows for this rule, e.g. "
                        + "German required; product and tech names as written")
        @Nullable
        String found) {

    RuleBreach toDomain() {
        String key = criterion;
        if (key == null || key.isBlank()) {
            throw new InvalidValueException(McpRefusal.RULE_CRITERION.with());
        }
        return new RuleBreach(key, quote, found);
    }
}
