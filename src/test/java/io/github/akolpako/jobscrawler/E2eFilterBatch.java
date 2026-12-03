package io.github.akolpako.jobscrawler;

import io.github.akolpako.jobscrawler.application.port.out.company.CompanyRepository;
import io.github.akolpako.jobscrawler.application.port.out.vacancy.VacancyRepository;
import io.github.akolpako.jobscrawler.domain.company.Company;
import io.github.akolpako.jobscrawler.domain.config.TitleRules;
import io.github.akolpako.jobscrawler.domain.fixture.CompanyFixture;
import io.github.akolpako.jobscrawler.domain.fixture.VacancyCardFixture;
import io.github.akolpako.jobscrawler.domain.fixture.VacancyFixture;
import io.github.akolpako.jobscrawler.domain.vacancy.Vacancy;
import java.time.Instant;
import java.time.LocalDate;

/**
 * Downloaded vacancies for a manual check of the filter stage on the test stand, stored on request only, so the
 * screens and counts of the end-to-end tests stay as {@link E2eData} leaves them. On the example preset's hard rules
 * one text fails Language and Employment, one fails Level, one passes, and one fails Country as a spare for the
 * checks of refused verdicts.
 */
final class E2eFilterBatch {

    private static final Instant DISCOVERED_AT = Instant.parse("2026-11-26T07:00:00Z");
    private static final LocalDate POSTED_AT = LocalDate.of(2026, 11, 25);

    private static final String TWO_RULES_TEXT = """
            Senior Java Engineer, Billing (temporary, 6 months)

            We are looking for a contractor to reinforce our billing team for a fixed term of 6 months.
            Fliessend Deutsch (C1) ist zwingend erforderlich.
            You build Spring Boot services on Kafka and PostgreSQL.""";
    private static final String ONE_RULE_TEXT = """
            Junior Java Developer

            This is a junior position for graduates with up to two years of experience.
            Permanent contract, English is our working language, hybrid in Bern.""";
    private static final String PASS_TEXT = """
            Senior Backend Engineer (Java)

            Permanent position in our payments platform team in Bern, hybrid with two office days a week.
            English is our working language; German is nice to have.
            You own Java 21 and Spring services end to end.""";
    private static final String SPARE_TEXT = """
            Senior Java Engineer

            Our office is in Munich, Germany; the role is not open to remote work from abroad.
            Permanent contract, English at work, Java and Spring in the main stack.""";

    private final VacancyRepository vacancies;
    private final CompanyRepository companies;

    E2eFilterBatch(VacancyRepository vacancies, CompanyRepository companies) {
        this.vacancies = vacancies;
        this.companies = companies;
    }

    private static final String COMPANY = "Gurten Software AG";

    /** Stores the batch once after a reset; a repeated call finds the company and stores nothing. */
    void seed() {
        if (companies.findAll().stream().anyMatch(stored -> COMPANY.equals(stored.name()))) {
            return;
        }
        Company company = companies.insert(
                CompanyFixture.create().unsaved().withName(COMPANY).build());
        storeFetched(company, "fb1", "Senior Java Engineer, Billing", TWO_RULES_TEXT);
        storeFetched(company, "fb2", "Junior Java Developer", ONE_RULE_TEXT);
        storeFetched(company, "fb3", "Senior Backend Engineer (Java)", PASS_TEXT);
        storeFetched(company, "fb4", "Senior Java Engineer", SPARE_TEXT);
    }

    private void storeFetched(Company company, String externalId, String role, String text) {
        Vacancy discovered = vacancies.insert(Vacancy.discover(
                VacancyCardFixture.create()
                        .withExternalId(externalId)
                        .withRole(role)
                        .withCompany(company.name())
                        .withPostedAt(POSTED_AT)
                        .build(),
                TitleRules.empty(),
                company.id(),
                DISCOVERED_AT));
        vacancies.update(VacancyFixture.create()
                .withId(discovered.id())
                .withExternalId(externalId)
                .withVersion(discovered.version())
                .withCompany(company.id(), company.name())
                .withRole(role)
                .withPostedAt(POSTED_AT)
                .withDiscoveredAt(DISCOVERED_AT)
                .withText(text)
                .fetched()
                .build());
    }
}
