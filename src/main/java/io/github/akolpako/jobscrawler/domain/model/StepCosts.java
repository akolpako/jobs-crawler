package io.github.akolpako.jobscrawler.domain.model;

import java.math.BigDecimal;
import java.util.Objects;

/** Dollars the steps of a {@link CostProfile} cost on one model; the client adds those of its two models. */
public record StepCosts(BigDecimal filter, BigDecimal translation, BigDecimal rating, BigDecimal briefs) {

    public StepCosts {
        Objects.requireNonNull(filter, "filter");
        Objects.requireNonNull(translation, "translation");
        Objects.requireNonNull(rating, "rating");
        Objects.requireNonNull(briefs, "briefs");
    }
}
