package io.github.akolpako.jobscrawler.adapter.in.rest.evaluation;

import io.github.akolpako.jobscrawler.domain.evaluation.Criteria;
import org.jspecify.annotations.Nullable;

/**
 * A hard rule. Fields may be {@code null} because a request may omit them.
 *
 * @param key     {@code null} in a request for a rule saved the first time: the server makes it of the label, and
 *                it never changes after
 * @param fail    when the vacancy is filtered out; {@code null} when the rule only marks
 * @param unclear when the vacancy passes with the rule's mark; {@code null} when the rule never marks
 * @param pass    what passes, for the agent; {@code null} when the rule gives none
 */
record HardRuleBody(
        @Nullable String key,
        @Nullable String label,
        @Nullable String fail,
        @Nullable String unclear,
        @Nullable String pass) {

    static HardRuleBody from(Criteria.HardRule rule) {
        return new HardRuleBody(rule.key(), rule.label(), rule.fail(), rule.unclear(), rule.pass());
    }
}
