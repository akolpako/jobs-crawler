package io.github.akolpako.jobscrawler.application.company;

import static io.github.akolpako.jobscrawler.application.fake.StoredVacancies.store;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.catchThrowable;

import io.github.akolpako.jobscrawler.application.fake.FakeApplicationRepository;
import io.github.akolpako.jobscrawler.application.fake.FakeCompanyLogoStore;
import io.github.akolpako.jobscrawler.application.fake.FakeCompanyRepository;
import io.github.akolpako.jobscrawler.application.fake.FakeCriteriaRepository;
import io.github.akolpako.jobscrawler.application.fake.FakeSettingsRepository;
import io.github.akolpako.jobscrawler.application.fake.FakeVacancyRepository;
import io.github.akolpako.jobscrawler.application.fake.ForwardingCompanyRepository;
import io.github.akolpako.jobscrawler.application.fake.MutableClock;
import io.github.akolpako.jobscrawler.application.port.in.company.BriefUpdate;
import io.github.akolpako.jobscrawler.application.port.in.company.UnknownCompanyException;
import io.github.akolpako.jobscrawler.application.port.out.company.CompanyRepository;
import io.github.akolpako.jobscrawler.application.port.out.company.DuplicateCompanyException;
import io.github.akolpako.jobscrawler.application.port.out.company.LogoPng;
import io.github.akolpako.jobscrawler.application.port.out.shared.ConcurrentUpdateException;
import io.github.akolpako.jobscrawler.application.shared.PipelineClock;
import io.github.akolpako.jobscrawler.domain.assertion.VacancyAssert;
import io.github.akolpako.jobscrawler.domain.company.Company;
import io.github.akolpako.jobscrawler.domain.company.Company.InterviewStyle;
import io.github.akolpako.jobscrawler.domain.company.CompanyEdit;
import io.github.akolpako.jobscrawler.domain.evaluation.Band;
import io.github.akolpako.jobscrawler.domain.evaluation.Rating;
import io.github.akolpako.jobscrawler.domain.evaluation.Score;
import io.github.akolpako.jobscrawler.domain.fixture.ApplicationFixture;
import io.github.akolpako.jobscrawler.domain.fixture.CompanyFixture;
import io.github.akolpako.jobscrawler.domain.fixture.CriteriaFixture;
import io.github.akolpako.jobscrawler.domain.fixture.SettingsFixture;
import io.github.akolpako.jobscrawler.domain.fixture.VacancyFixture;
import io.github.akolpako.jobscrawler.domain.shared.InvalidValueException;
import io.github.akolpako.jobscrawler.domain.vacancy.Vacancy;
import io.github.akolpako.jobscrawler.domain.vacancy.VacancyStatus;
import java.time.Instant;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.List;
import java.util.stream.Stream;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;

class CompanyServiceTest {

    private static final Instant NOW = Instant.parse("2026-11-15T08:00:00Z");

    private final FakeCompanyRepository companies = new FakeCompanyRepository();
    private final FakeVacancyRepository vacancies = new FakeVacancyRepository();
    private final FakeApplicationRepository applications = new FakeApplicationRepository();
    private final FakeCriteriaRepository criteria = new FakeCriteriaRepository();
    private final FakeCompanyLogoStore logos = new FakeCompanyLogoStore();
    private final FakeSettingsRepository settings = new FakeSettingsRepository();
    private final CompanyService service = serviceOver(companies);

    private CompanyService serviceOver(CompanyRepository store) {
        return new CompanyService(
                new CompanyStores(store, vacancies, applications, logos),
                new TakenNames(store, settings),
                new PipelineClock(settings, new MutableClock(NOW)));
    }

    private Company stored(CompanyFixture fixture) {
        return companies.insert(fixture.unsaved().withName("Example AG").build());
    }

    private Vacancy vacancyOf(Company company, VacancyFixture fixture) {
        return store(vacancies, fixture.withCompany(company.id(), company.name()));
    }

    private static CompanyFixture same(Company company) {
        return CompanyFixture.create().withId(company.id()).withName(company.name());
    }

    @Nested
    class Block {

        static Stream<VacancyFixture> waiting() {
            return Stream.of(
                    VacancyFixture.create().discovered(),
                    VacancyFixture.create().fetched(),
                    VacancyFixture.create().passed(1));
        }

        @ParameterizedTest
        @MethodSource("waiting")
        void update_blocked_filtersOutWaitingVacancies(VacancyFixture fixture) {
            Company company = stored(CompanyFixture.create());
            Vacancy vacancy = vacancyOf(company, fixture);

            service.update(same(company).withBlocked("Consulting").build());

            VacancyAssert.assertThat(vacancies.get(vacancy)).isCompanyBlocked();
        }

        @Test
        void update_blocked_keepsVacanciesWaitingForUser() {
            Company company = stored(CompanyFixture.create());
            Vacancy rated = vacancyOf(company, VacancyFixture.create().rated(Band.GREEN, 1));

            service.update(same(company).withBlocked("Consulting").build());

            VacancyAssert.assertThat(vacancies.get(rated)).hasStatus(VacancyStatus.NEW);
        }

        @Test
        void update_blocked_keepsOtherCompaniesVacancies() {
            Company company = stored(CompanyFixture.create());
            Company other = companies.insert(
                    CompanyFixture.create().unsaved().withName("Other AG").build());
            Vacancy vacancy = vacancyOf(other, VacancyFixture.create().fetched());

            service.update(same(company).withBlocked("Consulting").build());

            VacancyAssert.assertThat(vacancies.get(vacancy)).hasStatus(VacancyStatus.FETCHED);
        }

        @Test
        void update_unblocked_returnsBlockedVacancies() {
            Company company = stored(CompanyFixture.create().withBlocked("Consulting"));
            Vacancy vacancy = vacancyOf(company, VacancyFixture.create().companyBlocked());

            service.update(same(company).build());

            VacancyAssert.assertThat(vacancies.get(vacancy)).hasStatus(VacancyStatus.DISCOVERED);
        }

        @Test
        void update_unblocked_keepsVacanciesFilteredByCriterion() {
            Company company = stored(CompanyFixture.create().withBlocked("Consulting"));
            Vacancy vacancy = vacancyOf(company, VacancyFixture.create().filteredBy("language", "German C1", 1));

            service.update(same(company).build());

            VacancyAssert.assertThat(vacancies.get(vacancy)).hasStatus(VacancyStatus.FILTERED);
        }
    }

    @Nested
    class Watch {

        @Test
        void update_watched_leavesPassedToTheRating() {
            Company company = stored(CompanyFixture.create());
            Vacancy vacancy = vacancyOf(company, VacancyFixture.create().passed(1));
            Vacancy before = vacancies.get(vacancy);

            service.update(same(company).withWatch().build());

            VacancyAssert.assertThat(vacancies.get(vacancy)).hasSameStateAs(before);
        }

        @Test
        void update_watched_keepsRatedAsItIs() {
            Company company = stored(CompanyFixture.create());
            Vacancy vacancy = vacancyOf(company, VacancyFixture.create().rated(Band.GREEN, 1));
            Vacancy before = vacancies.get(vacancy);

            service.update(same(company).withWatch().build());

            VacancyAssert.assertThat(vacancies.get(vacancy)).hasSameStateAs(before);
        }

        @Test
        void update_watchEnded_keepsRatedAsItIs() {
            Company company = stored(CompanyFixture.create().withWatch());
            Vacancy vacancy = vacancyOf(company, VacancyFixture.create().rated(Band.GREEN, 1));
            Vacancy before = vacancies.get(vacancy);

            service.update(same(company).build());

            VacancyAssert.assertThat(vacancies.get(vacancy)).hasSameStateAs(before);
        }
    }

    @Test
    void update_storedCompany_replacesIt() {
        Company company = stored(CompanyFixture.create());
        Company changed = same(company).withAliases("Example Group").build();

        Company saved = service.update(changed);

        assertThat(companies.findById(company.id())).contains(saved);
        assertThat(saved).isEqualTo(changed.stored(company.id(), 1L));
    }

    @Test
    void update_companyChangedSinceRead_throwsConcurrentUpdate() {
        Company company = stored(CompanyFixture.create());
        service.update(same(company).withAliases("Example Group").build());

        assertThatThrownBy(() -> service.update(
                        same(company).withBlocked("Consulting only").build()))
                .isInstanceOf(ConcurrentUpdateException.class);
    }

    @Test
    void update_companyChangedSinceRead_leavesVacanciesAlone() {
        Company company = stored(CompanyFixture.create());
        Vacancy waiting = vacancyOf(company, VacancyFixture.create().fetched());
        service.update(same(company).withAliases("Example Group").build());

        catchThrowable(() ->
                service.update(same(company).withBlocked("Consulting only").build()));

        VacancyAssert.assertThat(vacancies.get(waiting)).hasStatus(VacancyStatus.FETCHED);
    }

    @Test
    void update_unknownCompany_throws() {
        Company unknown = CompanyFixture.create().withId("c9").build();

        assertThatThrownBy(() -> service.update(unknown)).isInstanceOf(UnknownCompanyException.class);
    }

    @Test
    void update_companyWithoutId_throws() {
        Company unsaved = CompanyFixture.create().unsaved().build();

        assertThatThrownBy(() -> service.update(unsaved)).isInstanceOf(IllegalArgumentException.class);
    }

    @Nested
    class Findings {

        private static final Company.Brief TODAYS_BRIEF = new Company.Brief("## New", LocalDate.of(2026, 11, 15));
        private static final Company.RedFlag LAYOFFS =
                new Company.RedFlag("Layoffs", "https://example.org", YearMonth.of(2026, 3));

        @Test
        void saveBrief_short_keepsTheFullBrief() {
            Company.Brief full = new Company.Brief("## Full", LocalDate.of(2026, 10, 1));
            Company company = stored(CompanyFixture.create().withBrief(new Company.Briefs(null, full)));

            Company saved = service.saveBrief(
                    company.id(), new BriefUpdate(BriefUpdate.Kind.SHORT, "## New", null, null, null));

            assertThat(saved.brief()).isEqualTo(new Company.Briefs(TODAYS_BRIEF, full));
        }

        @Test
        void saveBrief_searched_storesPagesAndSuggestionsWithTheBrief() {
            Company company = stored(CompanyFixture.create());
            Company.WebPage news = new Company.WebPage("https://example.com/news", "News");

            Company saved = service.saveBrief(
                    company.id(),
                    new BriefUpdate(BriefUpdate.Kind.SHORT, "## New", null, null, null)
                            .withSearch(List.of(news), List.of("<div>Search</div>")));

            assertThat(saved.brief().shortBrief().sources()).containsExactly(news);
            assertThat(saved.brief().shortBrief().searchSuggestions()).containsExactly("<div>Search</div>");
        }

        @Test
        void saveBrief_findings_replaceTheStoredOnes() {
            Company company = stored(CompanyFixture.create()
                    .withRedFlags(new Company.RedFlag("Old", "https://example.org/old", YearMonth.of(2025, 1)))
                    .withRating(3.1, 10, "glassdoor"));

            Company saved = service.saveBrief(
                    company.id(),
                    new BriefUpdate(
                            BriefUpdate.Kind.SHORT,
                            "## New",
                            List.of(LAYOFFS),
                            new Company.EmployerRating(3.9, null, "kununu"),
                            InterviewStyle.LEETCODE));

            assertThat(saved)
                    .extracting(Company::redFlags, Company::rating, Company::interviewStyle)
                    .containsExactly(
                            List.of(LAYOFFS), new Company.EmployerRating(3.9, null, "kununu"), InterviewStyle.LEETCODE);
        }

        @Test
        void saveBrief_noFindings_keepsTheStoredOnes() {
            Company company =
                    stored(CompanyFixture.create().withRedFlags(LAYOFFS).withInterviewStyle(InterviewStyle.PRACTICAL));

            Company saved =
                    service.saveBrief(company.id(), new BriefUpdate(BriefUpdate.Kind.FULL, "## New", null, null, null));

            assertThat(saved)
                    .extracting(Company::redFlags, Company::interviewStyle)
                    .containsExactly(List.of(LAYOFFS), InterviewStyle.PRACTICAL);
        }

        @Test
        void saveBrief_userChangedTheCompanyMeanwhile_keepsTheUsersChange() {
            Company company = stored(CompanyFixture.create());
            service.update(same(company).withBlocked("Consulting").build());

            service.saveBrief(company.id(), new BriefUpdate(BriefUpdate.Kind.SHORT, "## New", null, null, null));

            assertThat(companies.findById(company.id()).orElseThrow())
                    .extracting(Company::blocked, current -> current.brief().shortBrief())
                    .containsExactly(new Company.Block("Consulting"), TODAYS_BRIEF);
        }

        @Test
        void saveBrief_newRecentRedFlag_leavesTheRatingAsTheAgentGaveIt() {
            criteria.insert(CriteriaFixture.create().firstVersion(NOW));
            Company company = stored(CompanyFixture.create());
            Rating given = Rating.scored(List.of(1), List.of(), "Lead.", new Score(2, 63));
            Vacancy rated = vacancyOf(
                    company, VacancyFixture.create().withIdAndSource("a1").ratedAs(given, 1));

            service.saveBrief(
                    company.id(), new BriefUpdate(BriefUpdate.Kind.SHORT, "## New", List.of(LAYOFFS), null, null));

            VacancyAssert.assertThat(vacancies.get(rated)).evaluation().hasRating(given);
        }

        @Test
        void saveBrief_unknownCompany_throws() {
            BriefUpdate update = new BriefUpdate(BriefUpdate.Kind.SHORT, "## New", null, null, null);

            assertThatThrownBy(() -> service.saveBrief("c9", update)).isInstanceOf(UnknownCompanyException.class);
        }

        @Test
        void setReapplyAfter_date_isStored() {
            Company company = stored(CompanyFixture.create());

            service.setReapplyAfter(company.id(), LocalDate.of(2027, 5, 1));

            assertThat(companies.findById(company.id()).orElseThrow().reapplyAfter())
                    .isEqualTo(LocalDate.of(2027, 5, 1));
        }

        @Test
        void setReapplyAfter_null_liftsTheWait() {
            Company company = stored(CompanyFixture.create().withReapplyAfter(LocalDate.of(2027, 5, 1)));

            Company saved = service.setReapplyAfter(company.id(), null);

            assertThat(saved.reapplyAfter()).isNull();
        }
    }

    @Nested
    class Create {

        @Test
        void create_userFields_storesCompanyWithThem() {
            Company created = service.create(new CompanyEdit(
                    "Example Post", List.of("Muster Post"), null, false, new Company.Target("Bern", null)));

            assertThat(companies.findById(created.id()))
                    .get()
                    .extracting(Company::name, Company::aliases, Company::target)
                    .containsExactly("Example Post", List.of("Muster Post"), new Company.Target("Bern", null));
        }

        @Test
        void create_sameNameStored_throwsDuplicate() {
            stored(CompanyFixture.create());

            assertThatThrownBy(() -> service.create(new CompanyEdit("example ag", List.of(), null, false, null)))
                    .isInstanceOf(DuplicateCompanyException.class);
        }

        @Test
        void create_nameOfStoredWithoutItsSuffix_throwsDuplicate() {
            settings.save(SettingsFixture.create().withCompanySuffixes("Inc").build());
            companies.insert(
                    CompanyFixture.create().unsaved().withName("Bigtech Inc").build());

            assertThatThrownBy(() -> service.create(new CompanyEdit("bigtech", List.of(), null, false, null)))
                    .isInstanceOf(DuplicateCompanyException.class)
                    .hasMessage("A company named like 'bigtech' is already stored");
        }
    }

    @Nested
    class TakenName {

        private Company bigtech;
        private Company aare;

        @BeforeEach
        void storeTwoCompanies() {
            settings.save(
                    SettingsFixture.create().withCompanySuffixes("AG", "Inc").build());
            bigtech = companies.insert(CompanyFixture.create()
                    .unsaved()
                    .withName("Bigtech Inc")
                    .withAliases("Bigtech Cloud")
                    .build());
            aare = companies.insert(
                    CompanyFixture.create().unsaved().withName("Aare Data AG").build());
        }

        @Test
        void edit_renamedToOtherNameWithoutSuffix_throwsDuplicate() {
            assertThatThrownBy(() -> service.edit(
                            aare.id(), new CompanyEdit("bigtech", List.of(), null, false, null), aare.version()))
                    .isInstanceOf(DuplicateCompanyException.class)
                    .hasMessage("A company named like 'bigtech' is already stored");
        }

        @Test
        void edit_aliasIsOtherCompanysName_throwsDuplicate() {
            assertThatThrownBy(() -> service.edit(
                            aare.id(),
                            new CompanyEdit("Aare Data AG", List.of("Bigtech Inc"), null, false, null),
                            aare.version()))
                    .isInstanceOf(DuplicateCompanyException.class)
                    .hasMessage("A company named like 'Bigtech Inc' is already stored");
        }

        @Test
        void edit_aliasIsOtherCompanysAlias_throwsDuplicate() {
            assertThatThrownBy(() -> service.edit(
                            aare.id(),
                            new CompanyEdit("Aare Data AG", List.of("Bigtech Cloud AG"), null, false, null),
                            aare.version()))
                    .isInstanceOf(DuplicateCompanyException.class);
        }

        @Test
        void edit_oldPairSharingNameWithoutSuffix_isStored() {
            Company older = companies.insert(
                    CompanyFixture.create().unsaved().withName("Bigtech").build());

            Company edited =
                    service.edit(older.id(), new CompanyEdit("Bigtech", List.of(), null, true, null), older.version());

            assertThat(edited.watched()).isTrue();
        }

        @Test
        void edit_oldPairWithNewAliasOfOther_throwsDuplicate() {
            Company older = companies.insert(
                    CompanyFixture.create().unsaved().withName("Bigtech").build());

            assertThatThrownBy(() -> service.edit(
                            older.id(),
                            new CompanyEdit("Bigtech", List.of("Bigtech Cloud"), null, false, null),
                            older.version()))
                    .isInstanceOf(DuplicateCompanyException.class)
                    .hasMessage("A company named like 'Bigtech Cloud' is already stored");
        }

        @Test
        void edit_refusedName_leavesCompanyAsStored() {
            catchThrowable(() ->
                    service.edit(aare.id(), new CompanyEdit("bigtech", List.of(), null, false, null), aare.version()));

            assertThat(companies.findById(aare.id()))
                    .get()
                    .extracting(Company::name)
                    .isEqualTo("Aare Data AG");
        }

        @Test
        void edit_ownNameAndAliasWithOtherSuffix_isStored() {
            Company edited = service.edit(
                    bigtech.id(),
                    new CompanyEdit("Bigtech", List.of("Bigtech Cloud Inc"), null, false, null),
                    bigtech.version());

            assertThat(edited)
                    .extracting(Company::name, Company::aliases)
                    .containsExactly("Bigtech", List.of("Bigtech Cloud Inc", "Bigtech Inc"));
        }

        @Test
        void edit_suffixNotInSettings_isStored() {
            settings.save(SettingsFixture.create()
                    .withCompanySuffixes("AG")
                    .withVersion(0)
                    .build());

            Company edited =
                    service.edit(aare.id(), new CompanyEdit("bigtech", List.of(), null, false, null), aare.version());

            assertThat(edited.name()).isEqualTo("bigtech");
        }
    }

    @Nested
    class Edit {

        @Test
        void edit_currentVersion_changesUserFieldsAndKeepsFindings() {
            Company company = stored(CompanyFixture.create().withInterviewStyle(InterviewStyle.PRACTICAL));

            Company edited = service.edit(
                    company.id(),
                    new CompanyEdit("Example AG", List.of("Example"), null, false, null),
                    company.version());

            assertThat(edited)
                    .extracting(Company::aliases, Company::interviewStyle)
                    .containsExactly(List.of("Example"), InterviewStyle.PRACTICAL);
        }

        @Test
        void edit_renamed_storesOldNameAsAlias() {
            Company company = stored(CompanyFixture.create());

            service.edit(
                    company.id(), new CompanyEdit("Gelbe Post AG", List.of(), null, false, null), company.version());

            assertThat(companies.findById(company.id()).orElseThrow())
                    .extracting(Company::name, Company::aliases)
                    .containsExactly("Gelbe Post AG", List.of("Example AG"));
        }

        @Test
        void edit_staleVersion_isRefused() {
            Company company = stored(CompanyFixture.create());
            service.setReapplyAfter(company.id(), LocalDate.of(2027, 1, 1));

            assertThatThrownBy(() -> service.edit(
                            company.id(),
                            new CompanyEdit("Example AG", List.of("Example"), null, false, null),
                            company.version()))
                    .isInstanceOf(ConcurrentUpdateException.class);
        }

        @Test
        void edit_blocked_filtersOutWaitingVacancies() {
            Company company = stored(CompanyFixture.create());
            Vacancy vacancy = vacancyOf(company, VacancyFixture.create().fetched());

            service.edit(
                    company.id(),
                    new CompanyEdit("Example AG", List.of(), new Company.Block("Consulting"), false, null),
                    company.version());

            VacancyAssert.assertThat(vacancies.get(vacancy))
                    .hasStatus(VacancyStatus.FILTERED)
                    .isCompanyBlocked();
        }

        @Test
        void edit_unknownCompany_throws() {
            assertThatThrownBy(() -> service.edit("nope", new CompanyEdit("X", List.of(), null, false, null), 0))
                    .isInstanceOf(UnknownCompanyException.class);
        }
    }

    @Nested
    class Merge {

        private Company other(CompanyFixture fixture) {
            return companies.insert(
                    fixture.unsaved().withName("Example Schweiz").build());
        }

        @Test
        void merge_twoRecords_otherNameAndAliasesBecomeAliases() {
            Company keep = stored(CompanyFixture.create().withAliases("Example"));
            Company merged = other(CompanyFixture.create().withAliases("Example", "Beispiel"));

            Company kept = service.merge(keep.id(), merged.id());

            assertThat(kept.aliases()).containsExactly("Example", "Example Schweiz", "Beispiel");
        }

        @Test
        void merge_twoRecords_removesMergedOne() {
            Company keep = stored(CompanyFixture.create());
            Company merged = other(CompanyFixture.create());

            service.merge(keep.id(), merged.id());

            assertThat(companies.findAll()).extracting(Company::id).containsExactly(keep.id());
        }

        @Test
        void merge_mergedWithLogo_removesItsPicture() {
            Company keep = stored(CompanyFixture.create());
            Company merged = other(CompanyFixture.create());
            logos.save(merged.id(), new LogoPng(new byte[] {1}));

            service.merge(keep.id(), merged.id());

            assertThat(logos.find(merged.id())).isEmpty();
        }

        @Test
        void merge_vacanciesAndApplicationsOfMerged_moveToKept() {
            Company keep = stored(CompanyFixture.create());
            Company merged = other(CompanyFixture.create());
            Vacancy vacancy = vacancyOf(merged, VacancyFixture.create().rated(Band.GREEN, 1));
            applications.insert(
                    ApplicationFixture.create().withCompanyId(merged.id()).build());

            service.merge(keep.id(), merged.id());

            assertThat(vacancies.get(vacancy).companyId()).isEqualTo(keep.id());
            assertThat(applications.findByCompanyId(keep.id())).hasSize(1);
        }

        @Test
        void merge_keptBlocked_filtersOutMovedWaitingVacancies() {
            Company keep = stored(CompanyFixture.create().withBlocked("Consulting"));
            Company merged = other(CompanyFixture.create());
            Vacancy vacancy = vacancyOf(merged, VacancyFixture.create().fetched());

            service.merge(keep.id(), merged.id());

            VacancyAssert.assertThat(vacancies.get(vacancy))
                    .hasStatus(VacancyStatus.FILTERED)
                    .isCompanyBlocked();
        }

        @Test
        void merge_mergedBlockedKeptNot_blocksKeptAndItsVacancies() {
            Company keep = stored(CompanyFixture.create());
            Company merged = other(CompanyFixture.create().withBlocked("Consulting"));
            Vacancy own = vacancyOf(
                    keep, VacancyFixture.create().withIdAndSource("own").fetched());
            Vacancy moved = vacancyOf(
                    merged, VacancyFixture.create().withIdAndSource("moved").companyBlocked());

            Company kept = service.merge(keep.id(), merged.id());

            assertThat(kept.blocked()).isEqualTo(new Company.Block("Consulting"));
            assertThat(List.of(vacancies.get(own), vacancies.get(moved)))
                    .extracting(Vacancy::status)
                    .containsOnly(VacancyStatus.FILTERED);
        }

        @Test
        void merge_keptWatched_keepsMovedVacancyRated() {
            Company keep = stored(CompanyFixture.create().withWatch());
            Company merged = other(CompanyFixture.create());
            Vacancy vacancy = vacancyOf(merged, VacancyFixture.create().rated(Band.GREEN, 1));

            service.merge(keep.id(), merged.id());

            VacancyAssert.assertThat(vacancies.get(vacancy))
                    .hasStatus(VacancyStatus.NEW)
                    .evaluation()
                    .hasRating(vacancy.evaluation().findRating().orElseThrow());
        }

        @Test
        void merge_mergedBlockedMeanwhile_keepsTheBlock() {
            Company keep = stored(CompanyFixture.create());
            Company merged = other(CompanyFixture.create());
            Vacancy vacancy = vacancyOf(merged, VacancyFixture.create().fetched());
            CompanyService racing = serviceOver(new AnotherUserBlocksBeforeFirstDelete(companies));

            Company kept = racing.merge(keep.id(), merged.id());

            assertThat(kept.blocked()).isEqualTo(new Company.Block("Consulting"));
            VacancyAssert.assertThat(vacancies.get(vacancy)).isCompanyBlocked();
            assertThat(companies.findAll()).extracting(Company::id).containsExactly(keep.id());
        }

        @Test
        void merge_stoppedBeforeRemovingMerged_isFinishedByMergingAgain() {
            Company keep = stored(CompanyFixture.create().withAliases("Example"));
            Company merged = other(CompanyFixture.create());
            Vacancy vacancy = vacancyOf(merged, VacancyFixture.create().rated(Band.GREEN, 1));
            companies.update(companies.findById(keep.id()).orElseThrow().mergedWith(merged));

            Company kept = service.merge(keep.id(), merged.id());

            assertThat(kept.aliases()).containsExactly("Example", "Example Schweiz");
            assertThat(vacancies.get(vacancy).companyId()).isEqualTo(keep.id());
            assertThat(companies.findAll()).extracting(Company::id).containsExactly(keep.id());
        }

        @Test
        void merge_sameId_isRejected() {
            Company keep = stored(CompanyFixture.create());

            assertThatThrownBy(() -> service.merge(keep.id(), keep.id())).isInstanceOf(InvalidValueException.class);
        }

        @Test
        void merge_unknownMerged_throws() {
            Company keep = stored(CompanyFixture.create());

            assertThatThrownBy(() -> service.merge(keep.id(), "nope")).isInstanceOf(UnknownCompanyException.class);
        }
    }

    private static final class AnotherUserBlocksBeforeFirstDelete extends ForwardingCompanyRepository {

        private boolean blocked;

        AnotherUserBlocksBeforeFirstDelete(CompanyRepository delegate) {
            super(delegate);
        }

        @Override
        public void delete(Company company) {
            if (!blocked) {
                blocked = true;
                Company current = findById(company.id()).orElseThrow();
                update(current.withUserFields(
                        new CompanyEdit(
                                current.name(),
                                current.aliases(),
                                new Company.Block("Consulting"),
                                current.watched(),
                                current.target()),
                        current.version()));
            }
            super.delete(company);
        }
    }
}
