package io.github.akolpako.jobscrawler.adapter.in.mcp.evaluation;

import io.github.akolpako.jobscrawler.domain.evaluation.Criteria;
import org.jspecify.annotations.Nullable;

/**
 * A hard rule: reject by {@code fail}, mark by {@code unclear}; {@code pass} explains what passes.
 *
 * @param fail    {@code null} when the rule only marks
 * @param unclear {@code null} when the rule never marks
 * @param pass    {@code null} when the rule gives none
 */
record HardRuleView(
        String key,
        String label,
        @Nullable String fail,
        @Nullable String unclear,
        @Nullable String pass) {

    static HardRuleView from(Criteria.HardRule rule) {
        return new HardRuleView(rule.key(), rule.label(), rule.fail(), rule.unclear(), rule.pass());
    }
}
