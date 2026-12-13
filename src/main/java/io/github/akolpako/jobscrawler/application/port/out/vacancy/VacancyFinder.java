package io.github.akolpako.jobscrawler.application.port.out.vacancy;

import io.github.akolpako.jobscrawler.application.port.out.shared.Paging;
import io.github.akolpako.jobscrawler.application.port.out.shared.ResultPage;
import java.time.Instant;

/** Lists stored vacancies for people to browse. */
public interface VacancyFinder {

    /**
     * Newest stored first. A {@link VacancySearch#group()} of a band leaves out the vacancies on the watch list;
     * {@value VacancySearch#WATCH_GROUP} lists their rated ones and {@value VacancySearch#RATED_GROUP} every rated
     * vacancy.
     */
    ResultPage<VacancySummary> search(VacancySearch search, Paging paging);

    /**
     * The vacancies the employer closed after {@code since} while the user had shortlisted them, the agent was
     * preparing their application or it was ready; the latest closed first.
     */
    ResultPage<VacancySummary> closedInPreparationSince(Instant since, Paging paging);
}
