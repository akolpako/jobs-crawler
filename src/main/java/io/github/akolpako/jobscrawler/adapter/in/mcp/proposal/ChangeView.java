package io.github.akolpako.jobscrawler.adapter.in.mcp.proposal;

import io.github.akolpako.jobscrawler.adapter.in.mcp.shared.McpKeys;
import io.github.akolpako.jobscrawler.domain.proposal.RuleChange;
import io.github.akolpako.jobscrawler.domain.proposal.RuleValue;
import org.jspecify.annotations.Nullable;

/**
 * @param before a title word as a string, a hard rule, plus or minus as an object; absent for an add
 * @param after  as {@code before}; absent for a remove
 */
record ChangeView(
        String target,
        String op,
        @Nullable String key,
        @Nullable Object before,
        @Nullable Object after) {

    static ChangeView from(RuleChange change) {
        return new ChangeView(
                McpKeys.of(change.target()),
                McpKeys.of(change.op()),
                change.findKey().orElse(null),
                change.findBefore().map(ChangeView::view).orElse(null),
                change.findAfter().map(ChangeView::view).orElse(null));
    }

    private static Object view(RuleValue value) {
        return switch (value) {
            case RuleValue.TitleWord word -> word.word();
            case RuleValue.HardRuleValue rule -> rule;
            case RuleValue.ScoredRuleValue rule -> rule;
        };
    }
}
