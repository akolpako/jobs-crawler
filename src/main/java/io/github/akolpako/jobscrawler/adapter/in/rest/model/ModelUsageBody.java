package io.github.akolpako.jobscrawler.adapter.in.rest.model;

import io.github.akolpako.jobscrawler.application.port.in.model.ModelSpending;
import java.math.BigDecimal;

/**
 * The runs that called a model in a period: built-in evaluation, CV advice and card checks of collect runs.
 *
 * @param runs         runs that started in the last {@code days} days
 * @param costUsd      their cost in dollars, by the prices the server knows
 * @param unpricedRuns of the runs, those that used a model without a known price; {@code costUsd} leaves them out
 */
record ModelUsageBody(int days, int runs, BigDecimal costUsd, int unpricedRuns) {

    static ModelUsageBody from(ModelSpending spending) {
        return new ModelUsageBody(spending.days(), spending.runs(), spending.costUsd(), spending.unpricedRuns());
    }
}
