package io.github.akolpako.jobscrawler.domain.evaluation;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import io.github.akolpako.jobscrawler.domain.fixture.FilterResultFixture;
import java.time.Instant;
import java.util.List;
import org.junit.jupiter.api.Test;

class EvaluationTest {

    private static final Instant EVALUATED_AT = Instant.parse("2026-11-14T09:00:00Z");
    private static final Rating RATING = Rating.scored(List.of(1), List.of(), "Lead scope.", new Score(2, 85));

    @Test
    void screened_companyBlocked_throws() {
        assertThatThrownBy(() ->
                        new Evaluation.Screened(FilterResult.COMPANY_BLOCKED, List.of(), List.of(), 1, EVALUATED_AT))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void rated_rejectedByHardRule_throws() {
        FilterResult rejected = FilterResultFixture.rejected("language", "German C1 required");

        assertThatThrownBy(() -> new Evaluation.Rated(rejected, RATING, List.of(), List.of(), 1, EVALUATED_AT))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void findCriteriaVersion_companyBlocked_isEmpty() {
        Evaluation blocked = new Evaluation.CompanyBlocked(EVALUATED_AT);

        assertThat(blocked.findCriteriaVersion()).isEmpty();
    }

    @Test
    void findRating_screened_isEmpty() {
        Evaluation screened = new Evaluation.Screened(FilterResult.PASSED, List.of(), List.of(), 1, EVALUATED_AT);

        assertThat(screened.findRating()).isEmpty();
    }
}
