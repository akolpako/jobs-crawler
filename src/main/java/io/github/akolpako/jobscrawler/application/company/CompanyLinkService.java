package io.github.akolpako.jobscrawler.application.company;

import io.github.akolpako.jobscrawler.application.port.in.company.LinkCompaniesUseCase;
import io.github.akolpako.jobscrawler.application.port.out.config.SettingsRepository;
import io.github.akolpako.jobscrawler.application.port.out.vacancy.VacancyRepository;
import io.github.akolpako.jobscrawler.application.shared.OptimisticRetry;
import io.github.akolpako.jobscrawler.application.shared.PipelineClock;
import io.github.akolpako.jobscrawler.application.vacancy.VacancyChanges;
import io.github.akolpako.jobscrawler.domain.company.Company;
import io.github.akolpako.jobscrawler.domain.company.CompanyNames;
import io.github.akolpako.jobscrawler.domain.config.Settings;
import io.github.akolpako.jobscrawler.domain.vacancy.Vacancy;
import io.github.akolpako.jobscrawler.domain.vacancy.VacancyStatus;
import java.time.Instant;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

/**
 * Links vacancies without a company to theirs, one vacancy at a time with {@link OptimisticRetry}. The
 * company is found or created by {@link CompanyRegistry}, as for a new card; a blocked company filters the vacancy
 * out, as {@link CompanyService} does when the user blocks the company.
 */
public class CompanyLinkService implements LinkCompaniesUseCase {

    private static final Set<VacancyStatus> BLOCKABLE =
            EnumSet.of(VacancyStatus.DISCOVERED, VacancyStatus.FETCHED, VacancyStatus.PASSED);

    private final VacancyRepository vacancies;
    private final CompanyRegistry registry;
    private final SettingsRepository settings;
    private final PipelineClock clock;

    public CompanyLinkService(
            VacancyRepository vacancies, CompanyRegistry registry, SettingsRepository settings, PipelineClock clock) {
        this.vacancies = vacancies;
        this.registry = registry;
        this.settings = settings;
        this.clock = clock;
    }

    @Override
    public int linkVacancies() {
        List<Vacancy> unlinked = vacancies.findWithoutCompany();
        if (unlinked.isEmpty()) {
            return 0;
        }
        CompanyNames names = settings.find()
                .map(Settings::companyNames)
                .orElseGet(() -> new CompanyNames(Settings.DEFAULT_COMPANY_SUFFIXES));
        Map<String, Company> companies = registry.resolve(
                unlinked.stream()
                        .map(Vacancy::company)
                        .filter(Objects::nonNull)
                        .distinct()
                        .toList(),
                names);
        Instant now = clock.now();
        int linked = 0;
        for (Vacancy found : unlinked) {
            String name = Objects.requireNonNull(found.company(), "an unlinked vacancy names its company");
            Company company = Objects.requireNonNull(companies.get(name), "the registry resolves every name");
            if (VacancyChanges.change(
                    vacancies, found, vacancy -> vacancy.companyId() == null, vacancy -> link(vacancy, company, now))) {
                linked++;
            }
        }
        return linked;
    }

    private void link(Vacancy vacancy, Company company, Instant now) {
        vacancy.moveToCompany(Objects.requireNonNull(company.id(), "a stored company has an id"));
        if (company.blocked() != null && BLOCKABLE.contains(vacancy.status())) {
            vacancy.filterOutBlocked(now);
        }
    }
}
