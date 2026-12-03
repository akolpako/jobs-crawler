package io.github.akolpako.jobscrawler.adapter.in.mcp.evaluation;

import io.github.akolpako.jobscrawler.domain.evaluation.Criteria;

/** @param weight what the rule adds to the raw score */
public record RuleView(int n, String text, int weight) {

    public static RuleView from(Criteria.Rule rule) {
        return new RuleView(rule.n(), rule.text(), rule.weight());
    }
}
