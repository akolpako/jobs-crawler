package io.github.akolpako.jobscrawler.adapter.in.mcp.evaluation;

import io.github.akolpako.jobscrawler.domain.evaluation.Criteria;
import io.github.akolpako.jobscrawler.domain.evaluation.CriteriaVersion;
import java.time.Instant;
import java.util.List;

/** The criteria in full, for {@code criteria_get}. */
record CriteriaView(
        int version,
        Instant createdAt,
        List<HardRuleView> hardRules,
        List<RuleView> plus,
        List<RuleView> minus,
        ScoringView scoring,
        String notes) {

    static CriteriaView from(CriteriaVersion version) {
        Criteria criteria = version.criteria();
        return new CriteriaView(
                version.version(),
                version.createdAt(),
                criteria.hardRules().stream().map(HardRuleView::from).toList(),
                criteria.plus().stream().map(RuleView::from).toList(),
                criteria.minus().stream().map(RuleView::from).toList(),
                ScoringView.from(criteria),
                criteria.notes());
    }
}
