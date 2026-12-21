package io.github.akolpako.jobscrawler.domain.model;

import java.math.BigDecimal;
import java.util.Objects;

/**
 * Dollars the steps of a {@link CostProfile} cost on one model; the client adds those of its two models.
 *
 * @param briefs      the briefs of a first run
 * @param laterBriefs the briefs of a later run, which a first run's briefs replace in its estimate
 */
public record StepCosts(
        BigDecimal filter, BigDecimal translation, BigDecimal rating, BigDecimal briefs, BigDecimal laterBriefs) {

    public StepCosts {
        Objects.requireNonNull(filter, "filter");
        Objects.requireNonNull(translation, "translation");
        Objects.requireNonNull(rating, "rating");
        Objects.requireNonNull(briefs, "briefs");
        Objects.requireNonNull(laterBriefs, "laterBriefs");
    }
}
