package io.github.akolpako.jobscrawler.adapter.in.mcp.vacancy;

import io.github.akolpako.jobscrawler.domain.evaluation.Rating;
import io.github.akolpako.jobscrawler.domain.evaluation.Score;
import java.util.List;
import org.jspecify.annotations.Nullable;

/**
 * @param group the band of the score
 * @param raw   the sum of the weights; {@code null} for a rating stored without a score
 * @param score from 0 to 100; {@code null} for a rating stored without a score
 * @param minusQuotes the quotes of minuses found in the text, as {@code {n, quote}}
 */
record RatingView(
        String group,
        @Nullable Integer score,
        @Nullable Integer raw,
        List<Integer> plus,
        List<Integer> minus,
        String summary,
        List<MinusQuoteView> minusQuotes) {

    static @Nullable RatingView from(@Nullable Rating rating) {
        if (rating == null) {
            return null;
        }
        Score scored = rating.score();
        return new RatingView(
                rating.group(),
                scored == null ? null : scored.value(),
                scored == null ? null : scored.raw(),
                rating.plus(),
                rating.minus(),
                rating.summary(),
                rating.minusQuotes().stream().map(MinusQuoteView::from).toList());
    }
}
