package io.github.akolpako.jobscrawler.domain.vacancy;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import io.github.akolpako.jobscrawler.domain.shared.InvalidValueException;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

class VacancyStateTest {

    @ParameterizedTest
    @EnumSource(
            value = VacancyStatus.class,
            names = {"TITLE_REJECTED", "REJECTED", "PREPARING", "PREPARED", "APPLIED", "CLOSED"})
    void of_statusWithData_throws(VacancyStatus status) {
        assertThatThrownBy(() -> VacancyState.of(status)).isInstanceOf(IllegalArgumentException.class);
    }

    @ParameterizedTest
    @EnumSource(
            value = VacancyStatus.class,
            names = {"DISCOVERED", "FETCHED", "PASSED", "FILTERED", "NEW", "SHORTLISTED"})
    void of_statusWithoutData_isThatStatus(VacancyStatus status) {
        assertThat(VacancyState.of(status).status()).isEqualTo(status);
    }

    @Test
    void rejected_blankReason_throws() {
        assertThatThrownBy(() -> new VacancyState.Rejected(" ", "Other", null))
                .isInstanceOf(InvalidValueException.class);
    }

    @Test
    void preparing_withoutPreparation_throws() {
        assertThatThrownBy(() -> new VacancyState.Preparing(null)).isInstanceOf(NullPointerException.class);
    }
}
