package io.github.akolpako.jobscrawler.application.config;

import io.github.akolpako.jobscrawler.application.port.out.company.CompanyRepository;
import io.github.akolpako.jobscrawler.application.port.out.config.SettingsRepository;
import io.github.akolpako.jobscrawler.application.port.out.config.SourceConfigRepository;
import io.github.akolpako.jobscrawler.application.port.out.evaluation.CriteriaRepository;

/** The stores of the parts a configuration archive carries: sources, settings, criteria and companies. */
public record ConfigStores(
        SourceConfigRepository sources,
        SettingsRepository settings,
        CriteriaRepository criteria,
        CompanyRepository companies) {}
