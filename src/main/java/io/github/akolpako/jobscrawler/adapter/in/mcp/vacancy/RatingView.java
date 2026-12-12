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
 * @param plusFound   what the text shows for the pluses, in the rater's words; empty when none was given
 * @param minusFound  what the text shows for the minuses, in the rater's words; empty when none was given
 */
record RatingView(
        String group,
        @Nullable Integer score,
        @Nullable Integer raw,
        List<Integer> plus,
        List<Integer> minus,
        String summary,
        List<MinusQuoteView> minusQuotes,
        List<FindingView> plusFound,
        List<FindingView> minusFound) {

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
                rating.minusQuotes().stream().map(MinusQuoteView::from).toList(),
                rating.plusFound().stream().map(FindingView::from).toList(),
                rating.minusFound().stream().map(FindingView::from).toList());
    }
}
