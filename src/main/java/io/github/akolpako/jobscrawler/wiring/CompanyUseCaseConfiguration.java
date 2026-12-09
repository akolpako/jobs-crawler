package io.github.akolpako.jobscrawler.wiring;

import io.github.akolpako.jobscrawler.application.company.CompanyFacts;
import io.github.akolpako.jobscrawler.application.company.CompanyLinkService;
import io.github.akolpako.jobscrawler.application.company.CompanyLogoService;
import io.github.akolpako.jobscrawler.application.company.CompanyRegistry;
import io.github.akolpako.jobscrawler.application.company.CompanyService;
import io.github.akolpako.jobscrawler.application.company.CompanyStores;
import io.github.akolpako.jobscrawler.application.company.LogoStores;
import io.github.akolpako.jobscrawler.application.company.TakenNames;
import io.github.akolpako.jobscrawler.application.port.out.company.CompanyLogoStore;
import io.github.akolpako.jobscrawler.application.port.out.company.CompanyRepository;
import io.github.akolpako.jobscrawler.application.port.out.company.HomePageReader;
import io.github.akolpako.jobscrawler.application.port.out.company.LogoDownloader;
import io.github.akolpako.jobscrawler.application.port.out.config.SettingsRepository;
import io.github.akolpako.jobscrawler.application.port.out.tracker.ApplicationRepository;
import io.github.akolpako.jobscrawler.application.port.out.vacancy.VacancyRepository;
import io.github.akolpako.jobscrawler.application.shared.PipelineClock;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/** The beans of the companies. */
@Configuration(proxyBeanMethods = false)
class CompanyUseCaseConfiguration {

    @Bean
    CompanyRegistry companyRegistry(CompanyRepository companies) {
        return new CompanyRegistry(companies);
    }

    @Bean
    CompanyFacts companyFacts(CompanyRepository companies, ApplicationRepository applications, PipelineClock clock) {
        return new CompanyFacts(companies, applications, clock);
    }

    @Bean
    CompanyStores companyStores(
            CompanyRepository companies,
            VacancyRepository vacancies,
            ApplicationRepository applications,
            CompanyLogoStore logos) {
        return new CompanyStores(companies, vacancies, applications, logos);
    }

    @Bean
    TakenNames takenNames(CompanyRepository companies, SettingsRepository settings) {
        return new TakenNames(companies, settings);
    }

    @Bean
    CompanyService companyService(CompanyStores stores, TakenNames taken, PipelineClock clock) {
        return new CompanyService(stores, taken, clock);
    }

    @Bean
    LogoStores logoStores(CompanyRepository companies, VacancyRepository vacancies, CompanyLogoStore logos) {
        return new LogoStores(companies, vacancies, logos);
    }

    @Bean
    CompanyLogoService companyLogoService(
            LogoStores stores, LogoDownloader downloader, HomePageReader pages, PipelineClock clock) {
        return new CompanyLogoService(stores, downloader, pages, clock, Thread::sleep);
    }

    @Bean
    CompanyLinkService companyLinkService(
            VacancyRepository vacancies,
            CompanyRegistry companyRegistry,
            SettingsRepository settings,
            PipelineClock clock) {
        return new CompanyLinkService(vacancies, companyRegistry, settings, clock);
    }
}
