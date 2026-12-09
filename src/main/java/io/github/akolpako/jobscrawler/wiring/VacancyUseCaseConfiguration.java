package io.github.akolpako.jobscrawler.wiring;

import io.github.akolpako.jobscrawler.application.port.out.evaluation.CriteriaRepository;
import io.github.akolpako.jobscrawler.application.port.out.tracker.ApplicationRepository;
import io.github.akolpako.jobscrawler.application.port.out.vacancy.VacancyFinder;
import io.github.akolpako.jobscrawler.application.port.out.vacancy.VacancyRepository;
import io.github.akolpako.jobscrawler.application.port.out.vacancy.VacancyTraces;
import io.github.akolpako.jobscrawler.application.shared.PipelineClock;
import io.github.akolpako.jobscrawler.application.vacancy.DecisionService;
import io.github.akolpako.jobscrawler.application.vacancy.TranslationService;
import io.github.akolpako.jobscrawler.application.vacancy.VacancyQueryService;
import java.time.Clock;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/** The beans of the vacancies. */
@Configuration(proxyBeanMethods = false)
class VacancyUseCaseConfiguration {

    @Bean
    DecisionService decisionService(
            VacancyRepository vacancies,
            ApplicationRepository applications,
            CriteriaRepository criteria,
            VacancyTraces traces,
            PipelineClock clock) {
        return new DecisionService(vacancies, applications, criteria, traces, clock);
    }

    @Bean
    TranslationService translationService(VacancyRepository vacancies, Clock clock) {
        return new TranslationService(vacancies, clock);
    }

    @Bean
    VacancyQueryService vacancyQueryService(
            VacancyFinder finder, VacancyRepository vacancies, CriteriaRepository criteria, PipelineClock clock) {
        return new VacancyQueryService(finder, vacancies, criteria, clock);
    }
}
