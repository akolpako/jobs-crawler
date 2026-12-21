package io.github.akolpako.jobscrawler.adapter.in.rest.evaluation;

import io.github.akolpako.jobscrawler.domain.evaluation.Criteria;
import java.util.List;
import org.jspecify.annotations.Nullable;

/**
 * A hard rule as stored.
 *
 * @param fail    when the vacancy is filtered out; {@code null} when the rule only marks
 * @param unclear when the vacancy passes with the rule's mark; {@code null} when the rule never marks
 * @param pass    what passes, for the agent; {@code null} when the rule gives none
 * @param countries ISO codes of the countries the rule allows places in; empty when the rule names none
 */
record HardRuleBody(
        String key,
        String label,
        @Nullable String fail,
        @Nullable String unclear,
        @Nullable String pass,
        List<String> countries) {

    static HardRuleBody from(Criteria.HardRule rule) {
        return new HardRuleBody(rule.key(), rule.label(), rule.fail(), rule.unclear(), rule.pass(), rule.countries());
    }
}
