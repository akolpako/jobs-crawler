package io.github.akolpako.jobscrawler.adapter.in.mcp.proposal;

import com.fasterxml.jackson.annotation.JsonPropertyDescription;
import io.github.akolpako.jobscrawler.adapter.in.mcp.shared.McpRefusal;
import io.github.akolpako.jobscrawler.domain.proposal.RuleTarget;
import io.github.akolpako.jobscrawler.domain.proposal.RuleValue;
import io.github.akolpako.jobscrawler.domain.shared.InvalidValueException;
import java.util.List;
import org.jspecify.annotations.Nullable;

/** A rule in the format of its list: the fields of a hard rule, of a plus or minus, or one title word. */
record RuleInput(
        @JsonPropertyDescription("hard_rule: its key; leave out in after of an add, the server makes it of the label")
        @Nullable
        String key,

        @JsonPropertyDescription("hard_rule: its name; plus, minus: the short name, optional") @Nullable
        String label,

        @JsonPropertyDescription("hard_rule: when a vacancy is filtered out") @Nullable
        String fail,

        @JsonPropertyDescription("hard_rule: when a vacancy passes with the rule's mark") @Nullable
        String unclear,

        @JsonPropertyDescription("hard_rule: what passes, a hint for the agent") @Nullable
        String pass,

        @JsonPropertyDescription("hard_rule with fail: ISO codes of the countries it allows places in, like [\"CH\"]; "
                + "a rejection resting only on a city there is not taken")
        @Nullable
        List<String> countries,

        @JsonPropertyDescription("plus, minus: its number; leave out in after of an add, the server takes the next")
        @Nullable
        Integer n,

        @JsonPropertyDescription("plus, minus: the rule") @Nullable
        String text,

        @JsonPropertyDescription("plus, minus: the weight, 0 or more for a plus, 0 or less for a minus") @Nullable
        Integer weight,

        @JsonPropertyDescription("title_pass, title_fail, title_override: the word") @Nullable
        String word) {

    RuleValue toDomain(RuleTarget target) {
        return switch (target) {
            case HARD_RULE ->
                new RuleValue.HardRuleValue(
                        key, required(label, "label"), fail, unclear, pass, countries == null ? List.of() : countries);
            case PLUS, MINUS ->
                new RuleValue.ScoredRuleValue(n, required(text, "text"), required(weight, "weight"), label);
            case TITLE_PASS, TITLE_FAIL, TITLE_OVERRIDE -> new RuleValue.TitleWord(required(word, "word"));
        };
    }

    private static <T> T required(@Nullable T value, String field) {
        if (value == null) {
            throw new InvalidValueException(McpRefusal.PROPOSAL_FIELD.with(field));
        }
        return value;
    }
}
