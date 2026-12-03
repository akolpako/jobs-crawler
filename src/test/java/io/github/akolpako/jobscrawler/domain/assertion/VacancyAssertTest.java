package io.github.akolpako.jobscrawler.domain.assertion;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatExceptionOfType;

import io.github.akolpako.jobscrawler.domain.evaluation.Band;
import io.github.akolpako.jobscrawler.domain.evaluation.Score;
import io.github.akolpako.jobscrawler.domain.fixture.VacancyFixture;
import io.github.akolpako.jobscrawler.domain.vacancy.Vacancy;
import io.github.akolpako.jobscrawler.domain.vacancy.VacancyStatus;
import org.junit.jupiter.api.Test;

class VacancyAssertTest {

    @Test
    void hasSameStateAs_sameFields_passes() {
        Vacancy vacancy = VacancyFixture.create().rated(Band.GREEN, 1).build();

        assertThatCode(() -> VacancyAssert.assertThat(vacancy)
                        .hasSameStateAs(
                                VacancyFixture.create().rated(Band.GREEN, 1).build()))
                .doesNotThrowAnyException();
    }

    @Test
    void hasSameStateAs_otherVersion_fails() {
        Vacancy vacancy = VacancyFixture.create().withVersion(1L).build();

        assertThatExceptionOfType(AssertionError.class)
                .isThrownBy(() -> VacancyAssert.assertThat(vacancy)
                        .hasSameStateAs(VacancyFixture.create().withVersion(2L).build()));
    }

    @Test
    void hasSameStateAs_otherRating_fails() {
        Vacancy vacancy = VacancyFixture.create().rated(Band.GREEN, 1).build();

        assertThatExceptionOfType(AssertionError.class)
                .isThrownBy(() -> VacancyAssert.assertThat(vacancy)
                        .hasSameStateAs(
                                VacancyFixture.create().rated(Band.YELLOW, 1).build()));
    }

    @Test
    void evaluation_otherScore_namesTheVacancy() {
        Vacancy vacancy =
                VacancyFixture.create().withId("vacancy-1").rated(Band.GREEN, 1).build();

        assertThatExceptionOfType(AssertionError.class)
                .isThrownBy(() -> VacancyAssert.assertThat(vacancy).evaluation().hasScore(new Score(0, 0)))
                .withMessageContaining("score of evaluation (evaluation of vacancy vacancy-1)");
    }

    @Test
    void hasScore_notRated_fails() {
        Vacancy vacancy = VacancyFixture.create().passed(1).build();

        assertThatExceptionOfType(AssertionError.class)
                .isThrownBy(() -> VacancyAssert.assertThat(vacancy).evaluation().hasScore(new Score(0, 0)))
                .withMessageContaining("rating of evaluation");
    }

    @Test
    void isTitleRejectedFor_otherStatus_fails() {
        Vacancy vacancy = VacancyFixture.create().fetched().build();

        assertThatExceptionOfType(AssertionError.class)
                .isThrownBy(() -> VacancyAssert.assertThat(vacancy).isTitleRejectedFor(null))
                .withMessageContaining("status of vacancy");
    }

    @Test
    void hasStatus_sameStatus_passes() {
        Vacancy vacancy =
                VacancyFixture.create().decided(VacancyStatus.SHORTLISTED).build();

        assertThatCode(() -> VacancyAssert.assertThat(vacancy).hasStatus(VacancyStatus.SHORTLISTED))
                .doesNotThrowAnyException();
    }
}
