package io.github.akolpako.jobscrawler.wiring;

import io.github.akolpako.jobscrawler.application.port.out.company.CompanyRepository;
import io.github.akolpako.jobscrawler.application.port.out.config.SettingsRepository;
import io.github.akolpako.jobscrawler.application.port.out.tracker.ApplicationRepository;
import io.github.akolpako.jobscrawler.application.port.out.vacancy.VacancyRepository;
import io.github.akolpako.jobscrawler.application.shared.PipelineClock;
import io.github.akolpako.jobscrawler.application.tracker.ApplicationService;
import io.github.akolpako.jobscrawler.application.tracker.ApplicationTally;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/** The beans of the applications. */
@Configuration(proxyBeanMethods = false)
class TrackerUseCaseConfiguration {

    @Bean
    ApplicationTally applicationTally(ApplicationRepository applications, PipelineClock clock) {
        return new ApplicationTally(applications, clock);
    }

    @Bean
    ApplicationService applicationService(
            ApplicationRepository applications,
            CompanyRepository companies,
            SettingsRepository settings,
            VacancyRepository vacancies,
            PipelineClock clock) {
        return new ApplicationService(applications, companies, settings, vacancies, clock);
    }
}
