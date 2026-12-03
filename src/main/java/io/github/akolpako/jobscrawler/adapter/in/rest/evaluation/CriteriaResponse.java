package io.github.akolpako.jobscrawler.adapter.in.rest.evaluation;

import io.github.akolpako.jobscrawler.domain.evaluation.Criteria;
import io.github.akolpako.jobscrawler.domain.evaluation.CriteriaVersion;
import java.time.Instant;
import java.util.List;

/**
 * A saved version.
 *
 * @param lowest  the lowest raw score, the sum of the negative weights; it scores 0
 * @param highest the highest raw score, the sum of the positive weights; it scores 100
 * @param bands   the bands of the score, the same for every version
 */
record CriteriaResponse(
        int version,
        Instant createdAt,
        List<HardRuleBody> hardRules,
        List<CriteriaRuleBody> plus,
        List<CriteriaRuleBody> minus,
        int lowest,
        int highest,
        List<BandBody> bands,
        String notes) {

    static CriteriaResponse from(CriteriaVersion version) {
        Criteria criteria = version.criteria();
        return new CriteriaResponse(
                version.version(),
                version.createdAt(),
                criteria.hardRules().stream().map(HardRuleBody::from).toList(),
                criteria.plus().stream().map(CriteriaRuleBody::from).toList(),
                criteria.minus().stream().map(CriteriaRuleBody::from).toList(),
                criteria.lowest(),
                criteria.highest(),
                BandBody.all(),
                criteria.notes());
    }
}
