package io.github.akolpako.jobscrawler.domain.model;

import io.github.akolpako.jobscrawler.domain.shared.InvalidValueException;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.Objects;

/**
 * How far one run of the built-in evaluation goes.
 *
 * @param vacanciesPerStage how many vacancies a run takes for the filter and for the rating each
 * @param costUsd           in dollars, at most in cents: a run takes no batch, brief or translation whose estimated
 *                          price would take it past this, a batch shrinking to what is left; only a correction of a
 *                          batch already started may take it over; 0 means no limit by money, the default
 */
public record ModelLimits(int vacanciesPerStage, BigDecimal costUsd) {

    public static final int MAX_VACANCIES_PER_STAGE = 1000;
    public static final BigDecimal MAX_COST_USD = new BigDecimal("1000.00");
    public static final ModelLimits DEFAULT = new ModelLimits(100, new BigDecimal("0.00"));

    public ModelLimits {
        Objects.requireNonNull(costUsd, "costUsd");
        if (vacanciesPerStage < 1 || vacanciesPerStage > MAX_VACANCIES_PER_STAGE) {
            throw new InvalidValueException(ModelRefusal.VACANCIES_PER_STAGE.with(1, MAX_VACANCIES_PER_STAGE));
        }
        costUsd = cents(costUsd);
    }

    private static BigDecimal cents(BigDecimal amount) {
        if (amount.signum() < 0
                || amount.compareTo(MAX_COST_USD) > 0
                || amount.stripTrailingZeros().scale() > 2) {
            throw new InvalidValueException(ModelRefusal.COST_USD.with(MAX_COST_USD.toPlainString()));
        }
        return amount.setScale(2, RoundingMode.UNNECESSARY);
    }
}
