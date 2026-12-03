package io.github.akolpako.jobscrawler.adapter.in.mcp.evaluation;

import io.github.akolpako.jobscrawler.adapter.in.mcp.shared.McpKeys;
import io.github.akolpako.jobscrawler.adapter.in.mcp.shared.McpViews;
import io.github.akolpako.jobscrawler.adapter.in.mcp.vacancy.FilterView;
import io.github.akolpako.jobscrawler.adapter.in.mcp.vacancy.MarkView;
import io.github.akolpako.jobscrawler.domain.evaluation.MinusQuote;
import io.github.akolpako.jobscrawler.domain.evaluation.Rating;
import io.github.akolpako.jobscrawler.domain.evaluation.Score;
import io.github.akolpako.jobscrawler.domain.vacancy.Vacancy;
import java.util.List;
import org.jspecify.annotations.Nullable;

/**
 * @param group          the band of the score; {@code null} for a vacancy of the filter stage
 * @param score          from 0 to 100; {@code null} for a vacancy of the filter stage
 * @param filter         the hard rules' verdict as {@code vacancy_get} shows it
 * @param quotesNotFound the minuses whose quotes are not in the text and were dropped
 */
record AcceptedView(
        String id,
        String status,
        @Nullable String group,
        @Nullable Integer score,
        @Nullable FilterView filter,
        List<Integer> plus,
        List<Integer> minus,
        List<MarkView> marks,
        List<String> flags,
        List<Integer> quotesNotFound) {

    static AcceptedView from(Vacancy vacancy) {
        Rating rating = vacancy.evaluation().findRating().orElse(null);
        Score scored = rating == null ? null : rating.score();
        return new AcceptedView(
                McpViews.idOf(vacancy),
                McpKeys.of(vacancy.status()),
                rating == null ? null : rating.group(),
                scored == null ? null : scored.value(),
                FilterView.from(vacancy.evaluation().findFilter().orElse(null)),
                rating == null ? List.of() : rating.plus(),
                rating == null ? List.of() : rating.minus(),
                vacancy.evaluation().marks().stream().map(MarkView::from).toList(),
                vacancy.evaluation().flags(),
                rating == null
                        ? List.of()
                        : rating.missedQuotes().stream().map(MinusQuote::n).toList());
    }
}
