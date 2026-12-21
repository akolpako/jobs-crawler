package io.github.akolpako.jobscrawler.adapter.in.mcp.vacancy;

import io.github.akolpako.jobscrawler.application.port.in.company.QueryCompaniesUseCase;
import io.github.akolpako.jobscrawler.application.port.in.company.ShownCompanies;
import io.github.akolpako.jobscrawler.application.port.in.config.MainLanguageQuery;
import io.github.akolpako.jobscrawler.application.port.in.duplicate.QueryDuplicatesUseCase;
import io.github.akolpako.jobscrawler.domain.vacancy.Vacancy;
import java.util.stream.Stream;
import org.springframework.stereotype.Component;

/** The answer of {@code vacancy_get}: the vacancy with its group, its company's name and the user's language. */
@Component
public class VacancyViews {

    private final QueryDuplicatesUseCase duplicates;
    private final QueryCompaniesUseCase companies;
    private final MainLanguageQuery language;

    VacancyViews(QueryDuplicatesUseCase duplicates, QueryCompaniesUseCase companies, MainLanguageQuery language) {
        this.duplicates = duplicates;
        this.companies = companies;
        this.language = language;
    }

    VacancyView of(Vacancy vacancy, String id) {
        return VacancyView.from(
                vacancy,
                duplicates.related(id),
                ShownCompanies.of(companies, Stream.of(vacancy.companyId())),
                language.mainLanguage());
    }
}
