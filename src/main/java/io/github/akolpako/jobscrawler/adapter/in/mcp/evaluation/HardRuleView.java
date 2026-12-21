package io.github.akolpako.jobscrawler.adapter.in.mcp.evaluation;

import io.github.akolpako.jobscrawler.domain.evaluation.Criteria;
import java.util.List;
import org.jspecify.annotations.Nullable;

/**
 * A hard rule: reject by {@code fail}, mark by {@code unclear}; {@code pass} explains what passes.
 *
 * @param fail    {@code null} when the rule only marks
 * @param unclear {@code null} when the rule never marks
 * @param pass    {@code null} when the rule gives none
 * @param countries ISO codes of the countries the rule allows places in; a rejection resting only on a city there is
 *                  not taken
 */
record HardRuleView(
        String key,
        String label,
        @Nullable String fail,
        @Nullable String unclear,
        @Nullable String pass,
        List<String> countries) {

    static HardRuleView from(Criteria.HardRule rule) {
        return new HardRuleView(rule.key(), rule.label(), rule.fail(), rule.unclear(), rule.pass(), rule.countries());
    }
}
