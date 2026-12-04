package io.github.akolpako.jobscrawler.adapter.in.mcp.review;

import io.github.akolpako.jobscrawler.adapter.in.mcp.collect.RunView;
import io.github.akolpako.jobscrawler.application.port.in.review.Review;
import io.github.akolpako.jobscrawler.application.port.in.vacancy.OtherMarkInUse;
import io.github.akolpako.jobscrawler.application.port.in.vacancy.ReasonInUse;
import io.github.akolpako.jobscrawler.domain.shared.MainLanguage;
import java.util.List;
import org.jspecify.annotations.Nullable;

/**
 * @param duplicates    the doubtful pairs: same company, title and city on two sites, texts too different to merge
 * @param rejectReasons the keys and labels of vacancy_set_status, the most used first
 * @param otherMarks    the texts of the agent's other marks of the last 30 days, the most frequent first
 * @param language      the user's main language the agent writes proposals and notes in
 */
record ReviewView(
        @Nullable Integer criteriaVersion,
        List<ReviewListView> lists,
        DuplicatesView duplicates,
        List<RunView> lastCollects,
        ApplicationsView applications,
        List<ReasonView> rejectReasons,
        List<OtherMarkView> otherMarks,
        String language) {

    static ReviewView from(
            Review review, List<ReasonInUse> reasons, List<OtherMarkInUse> others, MainLanguage language) {
        return new ReviewView(
                review.criteriaVersion(),
                review.lists().stream().map(list -> ReviewListView.from(list)).toList(),
                DuplicatesView.from(review.duplicates()),
                review.lastCollects().stream().map(RunView::from).toList(),
                new ApplicationsView(review.applicationsThisMonth(), review.applicationsTotal()),
                reasons.stream().map(ReasonView::from).toList(),
                others.stream()
                        .map(other -> new OtherMarkView(other.text(), other.recent()))
                        .toList(),
                language.key());
    }
}
