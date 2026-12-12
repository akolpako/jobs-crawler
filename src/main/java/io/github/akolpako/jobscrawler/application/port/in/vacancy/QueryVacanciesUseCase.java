package io.github.akolpako.jobscrawler.application.port.in.vacancy;

import io.github.akolpako.jobscrawler.application.port.out.shared.Paging;
import io.github.akolpako.jobscrawler.application.port.out.shared.ResultPage;
import io.github.akolpako.jobscrawler.application.port.out.vacancy.VacancySearch;
import io.github.akolpako.jobscrawler.application.port.out.vacancy.VacancySummary;
import io.github.akolpako.jobscrawler.domain.vacancy.Vacancy;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/** Reads vacancies for the UI and the agent. */
public interface QueryVacanciesUseCase {

    /** How long a vacancy closed in preparation stays listed. */
    int CLOSED_FOR_DAYS = 30;

    /** Vacancies in every status, including the rejected ones; newest stored first. */
    ResultPage<VacancySummary> search(VacancySearch search, Paging paging);

    /**
     * The vacancies the employer closed in the last {@value #CLOSED_FOR_DAYS} days while the user had shortlisted
     * them, the agent was preparing their application or it was ready; the latest closed first.
     */
    ResultPage<VacancySummary> closedInPreparation(Paging paging);

    /**
     * The breakdowns of the scores of these vacancies by id, each by the criteria version it was rated by and each part
     * named as its chip, by what the text shows when the rater said so; a vacancy without a score has none.
     */
    Map<String, String> breakdowns(List<VacancySummary> vacancies);

    /** The vacancy with its text and history. */
    Optional<Vacancy> find(String id);
}
