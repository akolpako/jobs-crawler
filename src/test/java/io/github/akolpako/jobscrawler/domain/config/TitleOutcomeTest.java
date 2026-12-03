package io.github.akolpako.jobscrawler.domain.config;

import static org.assertj.core.api.Assertions.assertThat;

import io.github.akolpako.jobscrawler.domain.evaluation.FilterResult;
import io.github.akolpako.jobscrawler.domain.evaluation.Rating;
import io.github.akolpako.jobscrawler.domain.fixture.FilterResultFixture;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class TitleOutcomeTest {

    @ParameterizedTest
    @CsvSource({"green, GREEN", "yellow, YELLOW", "red, RED", "a, UNRATED", Rating.LEGACY_WATCH + ", UNRATED"})
    void of_ratingGroup_givesItsBand(String group, TitleOutcome expected) {
        TitleOutcome outcome = TitleOutcome.of(group, FilterResult.PASSED);

        assertThat(outcome).isEqualTo(expected);
    }

    @Test
    void of_rejectedByHardRule_isFiltered() {
        FilterResult rejected = FilterResultFixture.rejected("language", "Deutsch C2");

        TitleOutcome outcome = TitleOutcome.of(null, rejected);

        assertThat(outcome).isEqualTo(TitleOutcome.FILTERED);
    }

    @Test
    void of_companyBlocked_isUnrated() {
        TitleOutcome outcome = TitleOutcome.of(null, FilterResult.COMPANY_BLOCKED);

        assertThat(outcome).isEqualTo(TitleOutcome.UNRATED);
    }

    @Test
    void of_notJudged_isUnrated() {
        TitleOutcome outcome = TitleOutcome.of(null, null);

        assertThat(outcome).isEqualTo(TitleOutcome.UNRATED);
    }
}
