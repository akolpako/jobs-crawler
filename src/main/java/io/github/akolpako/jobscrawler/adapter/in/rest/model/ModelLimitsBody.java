package io.github.akolpako.jobscrawler.adapter.in.rest.model;

import io.github.akolpako.jobscrawler.domain.model.ModelLimits;
import java.math.BigDecimal;

/**
 * The limits of one run of the built-in evaluation.
 *
 * @param vacanciesPerStage from 1 to 1000: how many vacancies a run takes for the filter and for the rating each
 * @param costUsd           from 0 to 1000 dollars, at most in cents: a run takes no batch, brief or translation whose
 *                          estimated price would take it past this, a batch shrinking to what is left; only a
 *                          correction of a batch already started may take it over; 0 means no limit by money, the
 *                          default
 */
record ModelLimitsBody(int vacanciesPerStage, BigDecimal costUsd) {

    static ModelLimitsBody from(ModelLimits limits) {
        return new ModelLimitsBody(limits.vacanciesPerStage(), limits.costUsd());
    }
}
