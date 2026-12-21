package io.github.akolpako.jobscrawler.adapter.in.rest.model;

import io.github.akolpako.jobscrawler.domain.model.StepCosts;
import java.math.BigDecimal;

/**
 * Dollars the steps of the profile cost on one model, without the cache.
 *
 * @param briefs      the briefs of a first run, when every rated company gets one
 * @param laterBriefs the briefs of a later run, only of companies new to the installation; a later run costs the
 *                    same steps with these in place of {@code briefs}
 */
record StepCostsBody(
        BigDecimal filter, BigDecimal translation, BigDecimal rating, BigDecimal briefs, BigDecimal laterBriefs) {

    static StepCostsBody from(StepCosts costs) {
        return new StepCostsBody(
                costs.filter(), costs.translation(), costs.rating(), costs.briefs(), costs.laterBriefs());
    }
}
