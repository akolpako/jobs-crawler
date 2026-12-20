package io.github.akolpako.jobscrawler.adapter.in.mcp.vacancy;

import io.github.akolpako.jobscrawler.adapter.in.mcp.shared.McpKeys;
import io.github.akolpako.jobscrawler.adapter.in.mcp.shared.McpViews;
import io.github.akolpako.jobscrawler.application.port.in.company.ShownCompanies;
import io.github.akolpako.jobscrawler.application.port.in.duplicate.RelatedVacancy;
import io.github.akolpako.jobscrawler.domain.evaluation.Evaluation;
import io.github.akolpako.jobscrawler.domain.shared.MainLanguage;
import io.github.akolpako.jobscrawler.domain.vacancy.Vacancy;
import io.github.akolpako.jobscrawler.domain.vacancy.VacancyState;
import java.time.Instant;
import java.util.List;
import org.jspecify.annotations.Nullable;

/**
 * A vacancy with everything stored about it.
 *
 * @param company     the name of its stored company; the one the site gave while it has none
 * @param postedCompany the name the site gave, when it differs from {@code company} beyond case; {@code null} otherwise
 * @param duplicateOf the earlier vacancy it may repeat; {@code null} when there is none
 * @param watched     the vacancy is on the watch list
 * @param mergedInto  the vacancy it is merged into; {@code null} unless {@code merged}
 * @param closedReason why it is closed: {@code taken_down} when the site no longer shows it, {@code unseen} when no
 *                    search showed it for {@value io.github.akolpako.jobscrawler.domain.vacancy.UnseenPeriod#DAYS}
 *                    days of searches; a search that shows it again sends it back to {@code discovered}.
 *                    {@code null} unless {@code closed}
 * @param group       the other vacancies of its group of similar ones, earliest found first: merged with it or
 *                    linked to it, directly or through another one of them; empty when it stands alone
 * @param language    the user's main language the agent writes its own texts in
 */
record VacancyView(
        String id,
        @Nullable String company,
        @Nullable String postedCompany,
        @Nullable String companyId,
        String role,
        @Nullable String city,
        String status,
        List<SourceView> sources,
        AttrsView attrs,
        @Nullable FilterView filter,
        @Nullable RatingView rating,
        List<MarkView> marks,
        List<String> flags,
        @Nullable Integer criteriaVersion,
        @Nullable Instant evaluatedAt,
        @Nullable String rejectReason,
        @Nullable String rejectLabel,
        List<NoteView> decisions,
        List<ChangeView> history,
        @Nullable String titleMatch,
        @Nullable PreparationView preparation,
        @Nullable String text,
        @Nullable TranslationView translation,
        @Nullable DuplicateLinkView duplicateOf,
        boolean watched,
        @Nullable String mergedInto,
        @Nullable String closedReason,
        List<GroupMemberView> group,
        String language) {

    static VacancyView from(
            Vacancy vacancy, List<RelatedVacancy> group, ShownCompanies companies, MainLanguage language) {
        Evaluation evaluation = vacancy.evaluation();
        return new VacancyView(
                McpViews.idOf(vacancy),
                companies.nameOf(vacancy.companyId(), vacancy.company()),
                companies.postedOf(vacancy.companyId(), vacancy.company()),
                vacancy.companyId(),
                vacancy.role(),
                vacancy.city(),
                McpKeys.of(vacancy.status()),
                vacancy.sources().stream().map(SourceView::from).toList(),
                AttrsView.from(vacancy.attrs()),
                FilterView.from(evaluation.findFilter().orElse(null)),
                RatingView.from(evaluation.findRating().orElse(null)),
                evaluation.marks().stream().map(MarkView::from).toList(),
                evaluation.flags(),
                evaluation.findCriteriaVersion().orElse(null),
                evaluation.findEvaluatedAt().orElse(null),
                vacancy.rejection().map(VacancyState.Rejected::reason).orElse(null),
                vacancy.rejection().map(VacancyState.Rejected::label).orElse(null),
                vacancy.decisions().stream().map(NoteView::from).toList(),
                vacancy.history().stream().map(ChangeView::from).toList(),
                vacancy.titleMatch().orElse(null),
                PreparationView.from(vacancy.preparation().orElse(null)),
                vacancy.text(),
                TranslationView.from(vacancy.translation()),
                DuplicateLinkView.from(vacancy.duplicateOf()),
                vacancy.watched(),
                vacancy.mergedInto().orElse(null),
                vacancy.closedReason().map(McpKeys::of).orElse(null),
                group.stream()
                        .filter(member -> !McpViews.idOf(member.vacancy()).equals(McpViews.idOf(vacancy)))
                        .map(GroupMemberView::from)
                        .toList(),
                language.key());
    }
}
