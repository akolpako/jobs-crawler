package io.github.akolpako.jobscrawler.domain.evaluation;

import static org.assertj.core.api.Assertions.assertThat;

import io.github.akolpako.jobscrawler.domain.evaluation.Criteria.Rule;
import io.github.akolpako.jobscrawler.domain.fixture.CriteriaFixture;
import java.util.List;
import org.junit.jupiter.api.Test;

class BreakdownTest {

    @Test
    void of_scoredRating_namesEachRuleWithItsWeight() {
        Rating rating = Rating.scored(List.of(2), List.of(3), "Java team.", new Score(2, 63));

        assertThat(Breakdown.of(rating, CriteriaFixture.create().build()))
                .contains("+3 Java, Spring, Kafka; -1 Commute = 2, 63/100");
    }

    @Test
    void of_ratingWithoutScore_isEmpty() {
        Rating rating = new Rating("green", List.of(2), List.of(), "Java team.", null);

        assertThat(Breakdown.of(rating, CriteriaFixture.create().build())).isEmpty();
    }

    @Test
    void ofFound_partsWithFindings_namedByTheirWords() {
        Rating rating = new Rating(
                "yellow",
                List.of(2),
                List.of(3),
                "Java team.",
                new Score(2, 63),
                List.of(),
                List.of(),
                List.of(new Finding(2, "Java, Spring")),
                List.of(new Finding(3, "Zurich, 3 days")));

        assertThat(Breakdown.ofFound(rating, CriteriaFixture.create().build()))
                .contains("+3 Java, Spring; -1 Zurich, 3 days = 2, 63/100");
    }

    @Test
    void ofFound_partWithoutFinding_namedByItsRule() {
        Rating rating = new Rating(
                "yellow",
                List.of(2),
                List.of(3),
                "Java team.",
                new Score(2, 63),
                List.of(),
                List.of(),
                List.of(new Finding(2, "Java, Spring")),
                List.of());

        assertThat(Breakdown.ofFound(rating, CriteriaFixture.create().build()))
                .contains("+3 Java, Spring; -1 Commute = 2, 63/100");
    }

    @Test
    void ofFound_oldRatingWithoutFindings_namesEachRule() {
        Rating rating = Rating.scored(List.of(2), List.of(3), "Java team.", new Score(2, 63));

        assertThat(Breakdown.ofFound(rating, CriteriaFixture.create().build()))
                .contains("+3 Java, Spring, Kafka; -1 Commute = 2, 63/100");
    }

    @Test
    void ofFound_ratingWithoutScore_isEmpty() {
        Rating rating = new Rating("green", List.of(2), List.of(), "Java team.", null);

        assertThat(Breakdown.ofFound(rating, CriteriaFixture.create().build())).isEmpty();
    }

    @Test
    void text_noRules_saysNothing() {
        assertThat(Breakdown.text(new Score(0, 50), List.of(), List.of())).isEqualTo("nothing = 0, 50/100");
    }

    @Test
    void plus_numberTheCriteriaLack_keepsPlaceholderWeighingZero() {
        Rating rating = Rating.scored(List.of(1, 9), List.of(), "Lead.", new Score(4, 74));
        Criteria ratedBy =
                CriteriaFixture.create().withPlus(new Rule(1, "Lead scope", 4)).build();

        List<Rule> rules = Breakdown.plus(rating, ratedBy);

        assertThat(rules).containsExactly(new Rule(1, "Lead scope", 4), new Rule(9, "Plus 9", 0));
    }
}
