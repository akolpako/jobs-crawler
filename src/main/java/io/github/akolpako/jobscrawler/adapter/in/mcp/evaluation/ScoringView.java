package io.github.akolpako.jobscrawler.adapter.in.mcp.evaluation;

import io.github.akolpako.jobscrawler.domain.evaluation.Band;
import io.github.akolpako.jobscrawler.domain.evaluation.Criteria;
import java.util.Arrays;
import java.util.List;

/**
 * How the server scores a rating, for the agent to see which band its pluses and minuses lead to.
 *
 * @param lowest  the raw score that scores 0: the sum of the negative weights
 * @param highest the raw score that scores 100: the sum of the positive weights
 */
record ScoringView(String rule, int lowest, int highest, List<BandView> bands) {

    static ScoringView from(Criteria criteria) {
        return new ScoringView(
                "raw = the sum of the weights of the marked pluses and minuses; "
                        + "score = round(100 * (raw - lowest) / (highest - lowest)); the band follows the score",
                criteria.lowest(),
                criteria.highest(),
                Arrays.stream(Band.values())
                        .map(band -> new BandView(band.key(), band.from(), band.to()))
                        .toList());
    }
}
