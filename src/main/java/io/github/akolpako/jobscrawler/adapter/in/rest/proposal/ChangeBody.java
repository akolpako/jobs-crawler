package io.github.akolpako.jobscrawler.adapter.in.rest.proposal;

import io.github.akolpako.jobscrawler.adapter.in.rest.shared.ApiKeys;
import io.github.akolpako.jobscrawler.domain.proposal.RuleChange;
import io.github.akolpako.jobscrawler.domain.proposal.RuleValue;
import org.jspecify.annotations.Nullable;

/**
 * @param key    the rule changed: a hard rule's key, the number of a plus or minus, the title word; {@code null} for
 *               an add
 * @param before a title word as a string, a hard rule, plus or minus as an object; {@code null} for an add
 * @param after  as {@code before}; {@code null} for a remove
 */
record ChangeBody(
        String target,
        String op,
        @Nullable String key,
        @Nullable Object before,
        @Nullable Object after) {

    static ChangeBody from(RuleChange change) {
        return new ChangeBody(
                ApiKeys.of(change.target()),
                ApiKeys.of(change.op()),
                change.findKey().orElse(null),
                change.findBefore().map(ChangeBody::body).orElse(null),
                change.findAfter().map(ChangeBody::body).orElse(null));
    }

    private static Object body(RuleValue value) {
        return switch (value) {
            case RuleValue.TitleWord word -> word.word();
            case RuleValue.HardRuleValue rule -> rule;
            case RuleValue.ScoredRuleValue rule -> rule;
        };
    }
}
