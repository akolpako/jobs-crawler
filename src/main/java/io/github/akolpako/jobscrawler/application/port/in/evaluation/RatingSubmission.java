package io.github.akolpako.jobscrawler.application.port.in.evaluation;

import io.github.akolpako.jobscrawler.domain.evaluation.EvaluationRefusal;
import io.github.akolpako.jobscrawler.domain.evaluation.RatingRejection;
import io.github.akolpako.jobscrawler.domain.evaluation.RatingVerdict;
import io.github.akolpako.jobscrawler.domain.shared.InvalidValueException;
import java.util.Objects;
import org.jspecify.annotations.Nullable;

/**
 * The rating of one vacancy of a batch, or the rating's finding that it fails a hard filter. Exactly one of the two.
 *
 * @param verdict   the pluses, minuses and summary; {@code null} when the vacancy is rejected
 * @param rejection the hard filter that fails with its quote; {@code null} when the vacancy is rated
 */
public record RatingSubmission(
        String vacancyId,
        @Nullable RatingVerdict verdict,
        @Nullable RatingRejection rejection) {

    public RatingSubmission {
        Objects.requireNonNull(vacancyId, "vacancyId");
        if ((verdict == null) == (rejection == null)) {
            throw new InvalidValueException(EvaluationRefusal.RATING_OR_REJECTION.with(vacancyId));
        }
    }

    public RatingSubmission(String vacancyId, RatingVerdict verdict) {
        this(vacancyId, verdict, null);
    }

    public RatingSubmission(String vacancyId, RatingRejection rejection) {
        this(vacancyId, null, rejection);
    }
}
