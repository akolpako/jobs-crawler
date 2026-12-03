package io.github.akolpako.jobscrawler.application.company;

import io.github.akolpako.jobscrawler.application.port.out.company.CompanyLogoStore;
import io.github.akolpako.jobscrawler.application.port.out.company.CompanyRepository;
import io.github.akolpako.jobscrawler.application.port.out.vacancy.VacancyRepository;

/**
 * Where the logos of companies are read and written: the companies with what was tried, the postings with the links
 * the sites showed, and the pictures.
 */
public record LogoStores(CompanyRepository companies, VacancyRepository vacancies, CompanyLogoStore logos) {}
