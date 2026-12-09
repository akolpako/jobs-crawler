package io.github.akolpako.jobscrawler.wiring;

import io.github.akolpako.jobscrawler.application.onboarding.OnboardingService;
import io.github.akolpako.jobscrawler.application.onboarding.OnboardingStores;
import io.github.akolpako.jobscrawler.application.port.in.config.ConfigureUseCase;
import io.github.akolpako.jobscrawler.application.port.in.evaluation.ManageCriteriaUseCase;
import io.github.akolpako.jobscrawler.application.port.in.place.ManagePlacesUseCase;
import io.github.akolpako.jobscrawler.application.port.out.config.SettingsRepository;
import io.github.akolpako.jobscrawler.application.port.out.config.SourceConfigRepository;
import io.github.akolpako.jobscrawler.application.port.out.onboarding.CountryPresets;
import io.github.akolpako.jobscrawler.application.port.out.vacancy.VacancyRepository;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/** The beans of the first configuration of a database. */
@Configuration(proxyBeanMethods = false)
class OnboardingUseCaseConfiguration {

    @Bean
    OnboardingStores onboardingStores(
            SettingsRepository settings, SourceConfigRepository sources, VacancyRepository vacancies) {
        return new OnboardingStores(settings, sources, vacancies);
    }

    @Bean
    OnboardingService onboardingService(
            OnboardingStores stores,
            ConfigureUseCase configure,
            ManageCriteriaUseCase criteria,
            ManagePlacesUseCase places,
            CountryPresets presets) {
        return new OnboardingService(stores, configure, criteria, places, presets);
    }
}
