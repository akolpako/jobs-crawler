package io.github.akolpako.jobscrawler.adapter.in.rest.review;

import io.github.akolpako.jobscrawler.domain.evaluation.Criteria;
import org.jspecify.annotations.Nullable;

/**
 * @param weight what the rule adds to the raw score, in the criteria version the vacancy was rated by
 * @param label  the short name of the rule; {@code null} when the start of the text serves
 */
record ReviewRuleBody(
        int n, String text, int weight, @Nullable String label) {

    static ReviewRuleBody from(Criteria.Rule rule) {
        return new ReviewRuleBody(rule.n(), rule.text(), rule.weight(), rule.label());
    }
}
