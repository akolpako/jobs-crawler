package io.github.akolpako.jobscrawler.wiring;

import io.github.akolpako.jobscrawler.application.duplicate.DuplicateChecks;
import io.github.akolpako.jobscrawler.application.duplicate.DuplicateQueryService;
import io.github.akolpako.jobscrawler.application.duplicate.DuplicateService;
import io.github.akolpako.jobscrawler.application.port.out.duplicate.DuplicateDecisionRepository;
import io.github.akolpako.jobscrawler.application.port.out.place.PlaceRepository;
import io.github.akolpako.jobscrawler.application.port.out.vacancy.VacancyRepository;
import java.time.Clock;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/** The beans of the duplicates. */
@Configuration(proxyBeanMethods = false)
class DuplicateUseCaseConfiguration {

    @Bean
    DuplicateService duplicateService(VacancyRepository vacancies, DuplicateDecisionRepository decisions, Clock clock) {
        return new DuplicateService(vacancies, decisions, clock);
    }

    @Bean
    DuplicateQueryService duplicateQueryService(VacancyRepository vacancies, DuplicateDecisionRepository decisions) {
        return new DuplicateQueryService(vacancies, decisions);
    }

    @Bean
    DuplicateChecks duplicateChecks(
            VacancyRepository vacancies, PlaceRepository places, DuplicateDecisionRepository decisions) {
        return new DuplicateChecks(vacancies, places, decisions);
    }
}
