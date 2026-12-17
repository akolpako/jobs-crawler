package io.github.akolpako.jobscrawler.domain.vacancy;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import io.github.akolpako.jobscrawler.domain.shared.InvalidValueException;
import java.time.Instant;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

class VacancyStateTest {

    private static final Preparation PREPARATION =
            new Preparation(Instant.parse("2026-11-14T08:00:00Z"), "/notes/Example_Engineer.md", List.of());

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

    @Test
    void closed_unseenWithPreparation_throws() {
        assertThatThrownBy(() -> new VacancyState.Closed(PREPARATION, ClosedReason.UNSEEN))
                .isInstanceOf(IllegalArgumentException.class);
    }
}
