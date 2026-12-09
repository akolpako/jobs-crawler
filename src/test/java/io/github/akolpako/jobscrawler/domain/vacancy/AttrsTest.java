package io.github.akolpako.jobscrawler.domain.vacancy;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.Test;

class AttrsTest {

    @Test
    void create_currencyWithoutSalary_throws() {
        assertThatThrownBy(() -> new Attrs(null, null, "EUR", null, null, null))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("A currency EUR without a salary");
    }

    @Test
    void create_salaryWithoutCurrency_throws() {
        assertThatThrownBy(() -> new Attrs(100000, null, null, null, null, null))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("A salary without a currency");
    }

    @Test
    void orElse_salaryHere_keepsItWithItsCurrency() {
        Attrs here = new Attrs(24000, null, "EUR", null, null, null);

        assertThat(here.orElse(new Attrs(100000, 120000, "CHF", "German", null, null)))
                .isEqualTo(new Attrs(24000, null, "EUR", "German", null, null));
    }

    @Test
    void orElse_noSalaryHere_takesTheSalaryWithItsCurrency() {
        Attrs here = new Attrs(null, null, null, "English", null, null);

        assertThat(here.orElse(new Attrs(100000, 120000, "CHF", "German", null, null)))
                .isEqualTo(new Attrs(100000, 120000, "CHF", "English", null, null));
    }
}
