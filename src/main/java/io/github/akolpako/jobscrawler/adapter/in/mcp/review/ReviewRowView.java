package io.github.akolpako.jobscrawler.adapter.in.mcp.review;

import io.github.akolpako.jobscrawler.adapter.in.mcp.company.RedFlagView;
import io.github.akolpako.jobscrawler.adapter.in.mcp.shared.McpViews;
import io.github.akolpako.jobscrawler.adapter.in.mcp.vacancy.AttrsView;
import io.github.akolpako.jobscrawler.adapter.in.mcp.vacancy.SourceView;
import io.github.akolpako.jobscrawler.application.port.in.review.Review.ReviewFlag;
import io.github.akolpako.jobscrawler.application.port.in.review.Review.ReviewRow;
import io.github.akolpako.jobscrawler.domain.company.Company;
import io.github.akolpako.jobscrawler.domain.evaluation.Rating;
import io.github.akolpako.jobscrawler.domain.evaluation.Score;
import io.github.akolpako.jobscrawler.domain.vacancy.Vacancy;
import java.time.LocalDate;
import java.util.List;
import org.jspecify.annotations.Nullable;

/**
 * @param company        the name of its stored company; the name the site gave while it is linked to none
 * @param watched        the vacancy is on the watch list
 * @param companyWatched its company is on the watch list
 */
record ReviewRowView(
        String id,
        String role,
        @Nullable String company,
        @Nullable String companyId,
        @Nullable String city,
        @Nullable LocalDate postedAt,
        List<SourceView> sources,
        AttrsView attrs,
        @Nullable String group,
        @Nullable Integer score,
        @Nullable String breakdown,
        List<ReviewRuleView> plus,
        List<ReviewRuleView> minus,
        List<ReviewFlag> flags,
        @Nullable String summary,
        List<RedFlagView> redFlags,
        boolean watched,
        boolean companyWatched) {

    static ReviewRowView from(ReviewRow row) {
        Vacancy vacancy = row.vacancy();
        Rating rating = vacancy.evaluation().findRating().orElse(null);
        Company company = row.company();
        Score scored = rating == null ? null : rating.score();
        return new ReviewRowView(
                McpViews.idOf(vacancy),
                vacancy.role(),
                company == null ? vacancy.company() : company.name(),
                vacancy.companyId(),
                vacancy.city(),
                vacancy.postedAt(),
                vacancy.sources().stream().map(SourceView::from).toList(),
                AttrsView.from(vacancy.attrs()),
                rating == null ? null : rating.group(),
                scored == null ? null : scored.value(),
                row.breakdown(),
                ReviewRuleView.listOf(row.plus(), rating, Rating::foundOfPlus),
                ReviewRuleView.listOf(row.minus(), rating, Rating::foundOfMinus),
                row.flags(),
                rating == null ? null : rating.summary(),
                row.redFlags().stream().map(RedFlagView::from).toList(),
                vacancy.watched(),
                company != null && company.watched());
    }
}
