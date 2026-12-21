package io.github.akolpako.jobscrawler.domain.model;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import io.github.akolpako.jobscrawler.domain.shared.InvalidValueException;
import java.math.BigDecimal;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class ModelLimitsTest {

    @ParameterizedTest
    @ValueSource(ints = {0, 1001})
    void create_vacanciesOutOfRange_isRefused(int vacancies) {
        assertThatThrownBy(() -> new ModelLimits(vacancies, BigDecimal.ONE))
                .isInstanceOf(InvalidValueException.class)
                .hasMessage("limits.vacanciesPerStage must be from 1 to 1000");
    }

    @ParameterizedTest
    @ValueSource(strings = {"-0.01", "1000.01", "0.005"})
    void create_costOutOfRangeOrBelowCents_isRefused(String cost) {
        assertThatThrownBy(() -> new ModelLimits(100, new BigDecimal(cost)))
                .isInstanceOf(InvalidValueException.class)
                .hasMessage("limits.costUsd must be from 0 to 1000.00 dollars, at most in cents");
    }

    @Test
    void default_hasNoLimitByMoney() {
        assertThat(ModelLimits.DEFAULT.costUsd()).isEqualTo(new BigDecimal("0.00"));
    }

    @Test
    void create_costInWholeDollars_keepsItInCents() {
        ModelLimits limits = new ModelLimits(1000, new BigDecimal("1000"));

        assertThat(limits.costUsd()).isEqualTo(new BigDecimal("1000.00"));
    }

    @Test
    void create_costWithTrailingZeros_keepsItInCents() {
        ModelLimits limits = new ModelLimits(1, new BigDecimal("0.500"));

        assertThat(limits.costUsd()).isEqualTo(new BigDecimal("0.50"));
    }
}
