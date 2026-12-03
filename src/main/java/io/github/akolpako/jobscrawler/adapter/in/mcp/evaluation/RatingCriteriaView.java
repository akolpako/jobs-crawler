package io.github.akolpako.jobscrawler.adapter.in.mcp.evaluation;

import io.github.akolpako.jobscrawler.domain.evaluation.Criteria;
import java.util.List;

record RatingCriteriaView(
        int version,
        List<RuleView> plus,
        List<RuleView> minus,
        List<HardRuleView> hardRules,
        ScoringView scoring,
        String notes) {

    static RatingCriteriaView from(int version, Criteria criteria) {
        return new RatingCriteriaView(
                version,
                criteria.plus().stream().map(RuleView::from).toList(),
                criteria.minus().stream().map(RuleView::from).toList(),
                criteria.hardRules().stream().map(HardRuleView::from).toList(),
                ScoringView.from(criteria),
                criteria.notes());
    }
}
