package io.github.akolpako.jobscrawler.adapter.in.mcp.vacancy;

import io.github.akolpako.jobscrawler.application.port.in.company.QueryCompaniesUseCase;
import io.github.akolpako.jobscrawler.application.port.in.company.ShownCompanies;
import io.github.akolpako.jobscrawler.application.port.in.config.MainLanguageQuery;
import io.github.akolpako.jobscrawler.application.port.in.place.CountSpellingsUseCase;
import io.github.akolpako.jobscrawler.application.port.out.shared.ResultPage;
import io.github.akolpako.jobscrawler.application.port.out.vacancy.VacancySummary;
import java.time.Clock;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.function.Supplier;
import org.springframework.stereotype.Component;

/** The answer of {@code vacancies_search}: the page found and what the server tells besides it. */
@Component
public class SearchAnswers {

    private final CountSpellingsUseCase spellings;
    private final MainLanguageQuery language;
    private final QueryCompaniesUseCase companies;
    private final Clock clock;

    SearchAnswers(
            CountSpellingsUseCase spellings, MainLanguageQuery language, QueryCompaniesUseCase companies, Clock clock) {
        this.spellings = spellings;
        this.language = language;
        this.companies = companies;
        this.clock = clock;
    }

    /**
     * Takes the time before it runs the search, so whatever is evaluated after the answer is not older than it.
     * In milliseconds, as MongoDB keeps a moment: a finer one would be later than an evaluation right after it.
     */
    SearchView answer(Supplier<ResultPage<VacancySummary>> search) {
        Instant now = clock.instant().truncatedTo(ChronoUnit.MILLIS);
        ResultPage<VacancySummary> found = search.get();
        ShownCompanies shown =
                ShownCompanies.of(companies, found.items().stream().map(VacancySummary::companyId));
        return new SearchView(
                found.items().stream()
                        .map(vacancy -> SummaryView.from(vacancy, shown))
                        .toList(),
                found.paging().page(),
                found.paging().size(),
                found.total(),
                spellings.waitingForAgent(),
                language.mainLanguage().key(),
                now);
    }
}
