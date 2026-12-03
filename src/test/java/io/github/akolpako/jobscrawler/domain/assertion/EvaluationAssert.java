package io.github.akolpako.jobscrawler.domain.assertion;

import io.github.akolpako.jobscrawler.domain.evaluation.Criteria.Mark;
import io.github.akolpako.jobscrawler.domain.evaluation.Evaluation;
import io.github.akolpako.jobscrawler.domain.evaluation.FilterResult;
import io.github.akolpako.jobscrawler.domain.evaluation.Rating;
import io.github.akolpako.jobscrawler.domain.evaluation.Score;
import org.assertj.core.api.AbstractAssert;
import org.assertj.core.api.Assertions;

public final class EvaluationAssert extends AbstractAssert<EvaluationAssert, Evaluation> {

    private EvaluationAssert(Evaluation actual) {
        super(actual, EvaluationAssert.class);
    }

    public static EvaluationAssert assertThat(Evaluation actual) {
        return new EvaluationAssert(actual);
    }

    public EvaluationAssert hasFilter(FilterResult expected) {
        isNotNull();
        Assertions.assertThat(actual.findFilter()).as("filter of %s", subject()).contains(expected);
        return this;
    }

    public EvaluationAssert hasRating(Rating expected) {
        isNotNull();
        Assertions.assertThat(actual.findRating()).as("rating of %s", subject()).contains(expected);
        return this;
    }

    public EvaluationAssert isNotEvaluated() {
        isNotNull();
        Assertions.assertThat(actual).as("evaluation of %s", subject()).isInstanceOf(Evaluation.NotEvaluated.class);
        return this;
    }

    public EvaluationAssert hasNoRating() {
        isNotNull();
        Assertions.assertThat(actual.findRating()).as("rating of %s", subject()).isEmpty();
        return this;
    }

    public EvaluationAssert hasScore(Score expected) {
        isNotNull();
        Assertions.assertThat(actual.findRating())
                .as("rating of %s", subject())
                .get()
                .extracting(Rating::score)
                .as("score of %s", subject())
                .isEqualTo(expected);
        return this;
    }

    /** Exactly these flags, in this order; none when called without arguments. */
    public EvaluationAssert hasFlags(String... expected) {
        isNotNull();
        Assertions.assertThat(actual.flags()).as("flags of %s", subject()).containsExactly(expected);
        return this;
    }

    /** Exactly these marks, in this order; none when called without arguments. */
    public EvaluationAssert hasMarks(Mark... expected) {
        isNotNull();
        Assertions.assertThat(actual.marks()).as("marks of %s", subject()).containsExactly(expected);
        return this;
    }

    public EvaluationAssert hasCriteriaVersion(int expected) {
        isNotNull();
        Assertions.assertThat(actual.findCriteriaVersion())
                .as("criteriaVersion of %s", subject())
                .contains(expected);
        return this;
    }

    private String subject() {
        return descriptionText().isEmpty() ? "evaluation" : "evaluation (" + descriptionText() + ")";
    }
}
