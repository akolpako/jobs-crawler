package io.github.akolpako.jobscrawler.application.onboarding;

import io.github.akolpako.jobscrawler.application.port.out.config.SettingsRepository;
import io.github.akolpako.jobscrawler.application.port.out.config.SourceConfigRepository;
import io.github.akolpako.jobscrawler.application.port.out.vacancy.VacancyRepository;

/** The stores the onboarding writes, and the vacancies it counts. */
public record OnboardingStores(
        SettingsRepository settings, SourceConfigRepository sources, VacancyRepository vacancies) {}
