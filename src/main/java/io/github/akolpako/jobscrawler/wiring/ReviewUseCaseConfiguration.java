package io.github.akolpako.jobscrawler.wiring;

import io.github.akolpako.jobscrawler.application.port.out.company.CompanyRepository;
import io.github.akolpako.jobscrawler.application.port.out.config.SettingsRepository;
import io.github.akolpako.jobscrawler.application.port.out.config.SourceConfigRepository;
import io.github.akolpako.jobscrawler.application.port.out.evaluation.CriteriaRepository;
import io.github.akolpako.jobscrawler.application.port.out.run.RunRepository;
import io.github.akolpako.jobscrawler.application.port.out.vacancy.VacancyRepository;
import io.github.akolpako.jobscrawler.application.review.ReviewLists;
import io.github.akolpako.jobscrawler.application.review.ReviewService;
import io.github.akolpako.jobscrawler.application.shared.PipelineClock;
import io.github.akolpako.jobscrawler.application.tracker.ApplicationTally;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/** The beans of the Review lists. */
@Configuration(proxyBeanMethods = false)
class ReviewUseCaseConfiguration {

    @Bean
    ReviewLists reviewLists(
            VacancyRepository vacancies,
            CompanyRepository companies,
            CriteriaRepository criteria,
            SettingsRepository settings,
            PipelineClock clock) {
        return new ReviewLists(vacancies, companies, criteria, settings, clock);
    }

    @Bean
    ReviewService reviewService(
            ReviewLists lists,
            ApplicationTally applications,
            CriteriaRepository criteria,
            SourceConfigRepository sources,
            RunRepository runs) {
        return new ReviewService(lists, applications, criteria, sources, runs);
    }
}
