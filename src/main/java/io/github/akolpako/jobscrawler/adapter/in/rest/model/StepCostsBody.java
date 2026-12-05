package io.github.akolpako.jobscrawler.adapter.in.rest.model;

import io.github.akolpako.jobscrawler.domain.model.StepCosts;
import java.math.BigDecimal;

/** Dollars the steps of the profile cost on one model, without the cache and without thinking. */
record StepCostsBody(BigDecimal filter, BigDecimal translation, BigDecimal rating, BigDecimal briefs) {

    static StepCostsBody from(StepCosts costs) {
        return new StepCostsBody(costs.filter(), costs.translation(), costs.rating(), costs.briefs());
    }
}
