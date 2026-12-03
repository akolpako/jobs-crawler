package io.github.akolpako.jobscrawler.adapter.in.mcp.evaluation;

import io.github.akolpako.jobscrawler.domain.evaluation.Criteria;
import java.util.List;

record FilterCriteriaView(int version, List<HardRuleView> hardRules, String notes) {

    static FilterCriteriaView from(int version, Criteria criteria) {
        return new FilterCriteriaView(
                version, criteria.hardRules().stream().map(HardRuleView::from).toList(), criteria.notes());
    }
}
