package io.github.akolpako.jobscrawler.application.company;

import io.github.akolpako.jobscrawler.application.port.out.vacancy.VacancyRepository;
import io.github.akolpako.jobscrawler.domain.company.Company;
import java.util.Collection;
import java.util.Map;
import java.util.Objects;

/** Which companies lack a logo that a posting could give. */
final class LogoLinks {

    private LogoLinks() {}

    /** The links of postings of {@code companies} that hold no logo, by company id. */
    static Map<String, String> ofCompaniesWithout(Collection<Company> companies, VacancyRepository vacancies) {
        return vacancies.findLogoLinks(companies.stream()
                .filter(company -> !company.logo().stored())
                .map(company -> Objects.requireNonNull(company.id(), "stored company has no id"))
                .toList());
    }
}
