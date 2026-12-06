package io.github.akolpako.jobscrawler.application.port.in.model;

import java.math.BigDecimal;
import java.util.Objects;

/**
 * The runs of the built-in evaluation and the calls for CV advice of a period, and what they cost.
 *
 * @param costUsd      the cost of the runs whose prices are known, in dollars
 * @param unpricedRuns of the runs, those that used a model without a known price: {@code costUsd} leaves them out
 */
public record ModelSpending(int days, int runs, BigDecimal costUsd, int unpricedRuns) {

    public ModelSpending {
        Objects.requireNonNull(costUsd, "costUsd");
    }
}
