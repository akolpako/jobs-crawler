package io.github.akolpako.jobscrawler.adapter.in.rest.vacancy;

import io.github.akolpako.jobscrawler.domain.evaluation.Rating;
import io.github.akolpako.jobscrawler.domain.evaluation.Score;
import java.util.List;
import org.jspecify.annotations.Nullable;

/**
 * Plus and minus numbers of the criteria version the vacancy was rated by; their weights are in that version.
 *
 * @param group the band of the score
 * @param raw   the sum of the weights; {@code null} for a rating stored without a score
 * @param score from 0 to 100; {@code null} for a rating stored without a score
 * @param minusQuotes the quotes of minuses found in the text, to mark in it
 * @param plusFound   what the text shows for the pluses, in the rater's words; empty when none was given
 * @param minusFound  what the text shows for the minuses, in the rater's words; empty when none was given
 */
record RatingBody(
        String group,
        List<Integer> plus,
        List<Integer> minus,
        String summary,
        @Nullable Integer raw,
        @Nullable Integer score,
        List<MinusQuoteBody> minusQuotes,
        List<FindingBody> plusFound,
        List<FindingBody> minusFound) {

    static @Nullable RatingBody from(@Nullable Rating rating) {
        if (rating == null) {
            return null;
        }
        Score scored = rating.score();
        return new RatingBody(
                rating.group(),
                rating.plus(),
                rating.minus(),
                rating.summary(),
                scored == null ? null : scored.raw(),
                scored == null ? null : scored.value(),
                rating.minusQuotes().stream().map(MinusQuoteBody::from).toList(),
                rating.plusFound().stream().map(FindingBody::from).toList(),
                rating.minusFound().stream().map(FindingBody::from).toList());
    }
}
