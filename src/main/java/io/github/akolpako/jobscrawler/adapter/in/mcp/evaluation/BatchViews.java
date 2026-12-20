package io.github.akolpako.jobscrawler.adapter.in.mcp.evaluation;

import io.github.akolpako.jobscrawler.application.port.in.company.QueryCompaniesUseCase;
import io.github.akolpako.jobscrawler.application.port.in.company.ShownCompanies;
import io.github.akolpako.jobscrawler.application.port.in.config.MainLanguageQuery;
import io.github.akolpako.jobscrawler.application.port.in.evaluation.Batch;
import io.github.akolpako.jobscrawler.application.port.in.shared.PipelineCalendar;
import io.github.akolpako.jobscrawler.domain.vacancy.Vacancy;
import org.springframework.stereotype.Component;

/** A leased batch as the agent reads it: with the names of its vacancies' companies and the user's language. */
@Component
public class BatchViews {

    private final QueryCompaniesUseCase companies;
    private final PipelineCalendar calendar;
    private final MainLanguageQuery language;

    BatchViews(QueryCompaniesUseCase companies, PipelineCalendar calendar, MainLanguageQuery language) {
        this.companies = companies;
        this.calendar = calendar;
        this.language = language;
    }

    BatchView of(Batch batch) {
        return BatchView.from(
                batch,
                ShownCompanies.of(companies, batch.vacancies().stream().map(Vacancy::companyId)),
                calendar.today(),
                language.mainLanguage());
    }
}
