package io.github.akolpako.jobscrawler.adapter.in.rest.evaluation;

import io.github.akolpako.jobscrawler.domain.evaluation.Criteria;
import org.jspecify.annotations.Nullable;

/**
 * A plus or minus as stored.
 *
 * @param weight what the rule adds to the raw score: 0 or more for a plus, 0 or less for a minus
 * @param label  a short name for the breakdown and the reject reason; {@code null} when the start of the text
 *               serves
 */
record CriteriaRuleBody(
        int n, String text, int weight, @Nullable String label) {

    static CriteriaRuleBody from(Criteria.Rule rule) {
        return new CriteriaRuleBody(rule.n(), rule.text(), rule.weight(), rule.label());
    }
}
