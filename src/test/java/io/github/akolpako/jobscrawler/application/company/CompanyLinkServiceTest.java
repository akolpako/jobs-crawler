package io.github.akolpako.jobscrawler.application.company;

import static io.github.akolpako.jobscrawler.application.fake.StoredVacancies.store;
import static org.assertj.core.api.Assertions.assertThat;

import io.github.akolpako.jobscrawler.application.fake.FakeCompanyRepository;
import io.github.akolpako.jobscrawler.application.fake.FakeSettingsRepository;
import io.github.akolpako.jobscrawler.application.fake.FakeVacancyRepository;
import io.github.akolpako.jobscrawler.application.fake.MutableClock;
import io.github.akolpako.jobscrawler.application.shared.PipelineClock;
import io.github.akolpako.jobscrawler.domain.assertion.VacancyAssert;
import io.github.akolpako.jobscrawler.domain.company.Company;
import io.github.akolpako.jobscrawler.domain.evaluation.Band;
import io.github.akolpako.jobscrawler.domain.fixture.CompanyFixture;
import io.github.akolpako.jobscrawler.domain.fixture.VacancyFixture;
import io.github.akolpako.jobscrawler.domain.vacancy.Vacancy;
import io.github.akolpako.jobscrawler.domain.vacancy.VacancyStatus;
import java.time.Instant;
import org.junit.jupiter.api.Test;

class CompanyLinkServiceTest {

    private static final Instant NOW = Instant.parse("2026-11-19T08:00:00Z");

    private final FakeVacancyRepository vacancies = new FakeVacancyRepository();
    private final FakeCompanyRepository companies = new FakeCompanyRepository();
    private final CompanyLinkService service = new CompanyLinkService(
            vacancies,
            new CompanyRegistry(companies),
            new FakeSettingsRepository(),
            new PipelineClock(new FakeSettingsRepository(), new MutableClock(NOW)));

    private String unlinked(String company, VacancyFixture fixture) {
        return store(vacancies, fixture.withCompany(null, company)).id();
    }

    @Test
    void linkVacancies_unknownCompany_createsAndLinksIt() {
        String id = unlinked("Example AG", VacancyFixture.create().passed(1));

        int linked = service.linkVacancies();

        assertThat(linked).isEqualTo(1);
        assertThat(companies.findAll())
                .singleElement()
                .extracting(Company::name)
                .isEqualTo("Example AG");
        assertThat(vacancies.get(id).companyId())
                .isEqualTo(companies.findAll().getFirst().id());
    }

    @Test
    void linkVacancies_storedCompanyWithoutSuffix_linksToIt() {
        Company stored = companies.insert(
                CompanyFixture.create().unsaved().withName("Example").build());
        String id = unlinked("Example AG", VacancyFixture.create().passed(1));

        service.linkVacancies();

        assertThat(vacancies.get(id).companyId()).isEqualTo(stored.id());
        assertThat(companies.findAll()).hasSize(1);
    }

    @Test
    void linkVacancies_vacanciesOfOneCompany_shareIt() {
        String first = unlinked(
                "Example AG", VacancyFixture.create().withIdAndSource("a").passed(1));
        String second = unlinked(
                "Example AG", VacancyFixture.create().withIdAndSource("b").fetched());

        service.linkVacancies();

        assertThat(vacancies.get(first).companyId())
                .isNotNull()
                .isEqualTo(vacancies.get(second).companyId());
    }

    @Test
    void linkVacancies_hiddenEmployer_isLeftAlone() {
        String id = store(
                        vacancies,
                        VacancyFixture.create().withCompany(null, null).passed(1))
                .id();

        int linked = service.linkVacancies();

        assertThat(linked).isZero();
        assertThat(vacancies.get(id).companyId()).isNull();
        assertThat(companies.findAll()).isEmpty();
    }

    @Test
    void linkVacancies_secondRun_linksNothing() {
        unlinked("Example AG", VacancyFixture.create().passed(1));
        service.linkVacancies();

        int linked = service.linkVacancies();

        assertThat(linked).isZero();
    }

    @Test
    void linkVacancies_blockedCompany_filtersWaitingVacancyOut() {
        companies.insert(CompanyFixture.create()
                .unsaved()
                .withName("Example AG")
                .withBlocked("Consulting")
                .build());
        String id = unlinked("Example AG", VacancyFixture.create().fetched());

        service.linkVacancies();

        VacancyAssert.assertThat(vacancies.get(id))
                .hasStatus(VacancyStatus.FILTERED)
                .isCompanyBlocked();
    }

    @Test
    void linkVacancies_blockedCompany_leavesDecidedVacancyAsItIs() {
        companies.insert(CompanyFixture.create()
                .unsaved()
                .withName("Example AG")
                .withBlocked("Consulting")
                .build());
        String id = unlinked("Example AG", VacancyFixture.create().decided(VacancyStatus.SHORTLISTED));

        service.linkVacancies();

        VacancyAssert.assertThat(vacancies.get(id)).hasStatus(VacancyStatus.SHORTLISTED);
    }

    @Test
    void linkVacancies_watchedCompany_keepsRatedVacancyAsItIs() {
        companies.insert(CompanyFixture.create()
                .unsaved()
                .withName("Example AG")
                .withWatch()
                .build());
        String id = unlinked("Example AG", VacancyFixture.create().rated(Band.GREEN, 1));
        Vacancy before = vacancies.get(id);

        service.linkVacancies();

        VacancyAssert.assertThat(vacancies.get(id))
                .hasStatus(VacancyStatus.NEW)
                .evaluation()
                .hasRating(before.evaluation().findRating().orElseThrow());
    }
}
