package io.github.akolpako.jobscrawler.application.port.out.company;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import io.github.akolpako.jobscrawler.application.port.out.shared.ConcurrentUpdateException;
import io.github.akolpako.jobscrawler.domain.company.Company;
import io.github.akolpako.jobscrawler.domain.company.Company.Brief;
import io.github.akolpako.jobscrawler.domain.company.Company.Briefs;
import io.github.akolpako.jobscrawler.domain.company.Company.InterviewStyle;
import io.github.akolpako.jobscrawler.domain.company.Company.RedFlag;
import io.github.akolpako.jobscrawler.domain.company.Company.WebPage;
import io.github.akolpako.jobscrawler.domain.company.CompanyLogo;
import io.github.akolpako.jobscrawler.domain.fixture.CompanyFixture;
import java.time.Instant;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.List;
import org.junit.jupiter.api.Test;

public abstract class CompanyRepositoryContract {

    private static final Company EVERY_FIELD = CompanyFixture.create()
            .unsaved()
            .withName("Example Post AG")
            .withAliases("Muster Post", "Gelbe Post")
            .withBlocked("Consulting only")
            .withWatch()
            .withTarget("Bern", "https://careers.example.com")
            .withInterviewStyle(InterviewStyle.LEETCODE)
            .withRedFlags(new RedFlag("200 layoffs", "https://news.example.com/layoffs", YearMonth.of(2026, 3)))
            .withRating(3.9, 412, "kununu")
            .withBrief(new Briefs(
                    new Brief(
                            "## Summary\nPostal services.",
                            LocalDate.of(2026, 11, 13),
                            List.of(
                                    new WebPage("https://news.example.com/layoffs", "Layoffs"),
                                    new WebPage("https://careers.example.com", null))),
                    new Brief("## Interviews\nTwo rounds.", LocalDate.of(2026, 11, 14))))
            .withReapplyAfter(LocalDate.of(2027, 5, 1))
            .withLogoStored("https://media.jobs.ch/images/1", Instant.parse("2026-11-20T08:00:00Z"))
            .build();

    protected abstract CompanyRepository repository();

    @Test
    void insert_newCompany_assignsId() {
        Company stored = repository().insert(CompanyFixture.create().unsaved().build());

        assertThat(stored.id()).isNotBlank();
    }

    @Test
    void insert_everyField_isFoundUnchanged() {
        Company stored = repository().insert(EVERY_FIELD);

        assertThat(repository().findById(stored.id()))
                .get()
                .usingRecursiveComparison()
                .ignoringFields("id", "version")
                .isEqualTo(EVERY_FIELD);
    }

    @Test
    void update_logoRefused_isFoundWithItsReason() {
        Company stored = repository().insert(Company.named("Example AG"));
        Company refused = stored.withLogo(new CompanyLogo.Refused(
                "https://example.com/logo.png", "answered HTTP 503", Instant.parse("2026-11-20T08:00:00Z"), true, 2));

        Company updated = repository().update(refused);

        assertThat(repository().findById(stored.id()))
                .get()
                .extracting(Company::logo)
                .isEqualTo(updated.logo());
    }

    @Test
    void update_logoRefusedThenForgotten_isFoundWithoutLogo() {
        Company stored = repository().insert(Company.named("Example AG"));
        Company refused = repository()
                .update(stored.withLogo(new CompanyLogo.Refused(
                        "https://example.com", "answered HTTP 404", Instant.parse("2026-11-20T08:00:00Z"))));

        repository().update(refused.withLogo(CompanyLogo.NONE));

        assertThat(repository().findById(stored.id()))
                .get()
                .extracting(Company::logo)
                .isEqualTo(CompanyLogo.NONE);
    }

    @Test
    void update_logoNotFound_isFoundSo() {
        Company stored = repository().insert(Company.named("Example AG"));

        Company updated =
                repository().update(stored.withLogo(new CompanyLogo.NotFound(Instant.parse("2026-11-20T08:00:00Z"))));

        assertThat(repository().findById(stored.id()))
                .get()
                .extracting(Company::logo)
                .isEqualTo(updated.logo());
    }

    @Test
    void insert_nothingKnown_isFoundUnchanged() {
        Company stored = repository().insert(Company.named("Example AG"));

        assertThat(repository().findById(stored.id())).contains(stored);
    }

    @Test
    void insert_companyWithId_isRejected() {
        Company saved = CompanyFixture.create().withId("company-1").build();

        assertThatThrownBy(() -> repository().insert(saved)).isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void insert_twoCompanies_getDifferentIds() {
        Company first = repository().insert(Company.named("Example AG"));

        Company second = repository().insert(Company.named("Example"));

        assertThat(second.id()).isNotEqualTo(first.id());
    }

    @Test
    void insert_sameNameKey_throwsDuplicate() {
        repository().insert(Company.named("Example AG"));

        assertThatThrownBy(() -> repository().insert(Company.named("EXAMPLE A.G.")))
                .isInstanceOf(DuplicateCompanyException.class);
    }

    @Test
    void insert_newCompany_startsAtVersionZero() {
        assertThat(repository().insert(Company.named("Example AG")).version()).isZero();
    }

    @Test
    void update_storedCompany_replacesIt() {
        Company stored = repository().insert(Company.named("Example AG"));
        Company blocked = CompanyFixture.create()
                .withId(stored.id())
                .withName("Example AG")
                .withBlocked("Consulting only")
                .build();

        Company saved = repository().update(blocked);

        assertThat(repository().findById(stored.id())).contains(saved);
        assertThat(saved).usingRecursiveComparison().ignoringFields("version").isEqualTo(blocked);
        assertThat(saved.version()).isEqualTo(1L);
    }

    @Test
    void update_staleVersion_throwsConcurrentUpdate() {
        Company stored = repository().insert(Company.named("Example AG"));
        repository().update(stored);

        assertThatThrownBy(() -> repository().update(stored)).isInstanceOf(ConcurrentUpdateException.class);
    }

    @Test
    void update_nameOfOtherCompany_throwsDuplicate() {
        repository().insert(Company.named("Example AG"));
        Company other = repository().insert(Company.named("Other AG"));
        Company renamed = CompanyFixture.create()
                .withId(other.id())
                .withName("Example AG")
                .build();

        assertThatThrownBy(() -> repository().update(renamed)).isInstanceOf(DuplicateCompanyException.class);
    }

    @Test
    void update_unknownId_isRejected() {
        Company unknown =
                CompanyFixture.create().withId("0123456789abcdef01234567").build();

        assertThatThrownBy(() -> repository().update(unknown)).isInstanceOf(ConcurrentUpdateException.class);
    }

    @Test
    void update_companyWithoutId_isRejected() {
        Company unsaved = CompanyFixture.create().unsaved().build();

        assertThatThrownBy(() -> repository().update(unsaved)).isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void findById_unknownId_isEmpty() {
        assertThat(repository().findById("0123456789abcdef01234567")).isEmpty();
    }

    @Test
    void findByIds_storedAndUnknown_returnsStoredOnly() {
        Company arvenholz = repository()
                .insert(CompanyFixture.create().unsaved().withName("Arvenholz").build());
        repository()
                .insert(CompanyFixture.create()
                        .unsaved()
                        .withName("Seetal Bahn")
                        .build());
        Company sonnenberg = repository()
                .insert(CompanyFixture.create().unsaved().withName("sonnenberg").build());

        assertThat(repository().findByIds(List.of(arvenholz.id(), sonnenberg.id(), "0123456789abcdef01234567")))
                .extracting(Company::name)
                .containsExactlyInAnyOrder("Arvenholz", "sonnenberg");
    }

    @Test
    void findAll_severalStored_ordersByNameIgnoringCase() {
        repository().insert(Company.named("sonnenberg"));
        repository().insert(Company.named("Arvenholz"));
        repository().insert(Company.named("Seetal Bahn"));

        assertThat(repository().findAll())
                .extracting(Company::name)
                .containsExactly("Arvenholz", "Seetal Bahn", "sonnenberg");
    }

    @Test
    void delete_storedCompany_isGone() {
        Company stored = repository().insert(CompanyFixture.create().unsaved().build());

        repository().delete(stored);

        assertThat(repository().findById(stored.id())).isEmpty();
    }

    @Test
    void delete_goneAlready_doesNothing() {
        Company stored = repository().insert(CompanyFixture.create().unsaved().build());
        repository().delete(stored);

        repository().delete(stored);

        assertThat(repository().findAll()).isEmpty();
    }

    @Test
    void delete_changedSinceRead_isRefusedAndKeepsIt() {
        Company stored = repository().insert(CompanyFixture.create().unsaved().build());
        repository().update(stored);

        assertThatThrownBy(() -> repository().delete(stored)).isInstanceOf(ConcurrentUpdateException.class);
        assertThat(repository().findById(stored.id())).isPresent();
    }
}
