package io.github.akolpako.jobscrawler.application.company;

import io.github.akolpako.jobscrawler.application.port.out.company.CompanyLogoStore;
import io.github.akolpako.jobscrawler.application.port.out.company.CompanyRepository;
import io.github.akolpako.jobscrawler.application.port.out.tracker.ApplicationRepository;
import io.github.akolpako.jobscrawler.application.port.out.vacancy.VacancyRepository;

/** The stores a change of a company writes to: the company, its vacancies, its applications and its logo. */
public record CompanyStores(
        CompanyRepository companies,
        VacancyRepository vacancies,
        ApplicationRepository applications,
        CompanyLogoStore logos) {}
