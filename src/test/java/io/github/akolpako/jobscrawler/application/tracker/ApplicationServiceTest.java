package io.github.akolpako.jobscrawler.application.tracker;

import static io.github.akolpako.jobscrawler.application.fake.StoredVacancies.store;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.entry;

import io.github.akolpako.jobscrawler.application.fake.FakeApplicationRepository;
import io.github.akolpako.jobscrawler.application.fake.FakeCompanyRepository;
import io.github.akolpako.jobscrawler.application.fake.FakeSettingsRepository;
import io.github.akolpako.jobscrawler.application.fake.FakeVacancyRepository;
import io.github.akolpako.jobscrawler.application.fake.ForwardingApplicationRepository;
import io.github.akolpako.jobscrawler.application.fake.MutableClock;
import io.github.akolpako.jobscrawler.application.port.in.shared.SettingsNotConfiguredException;
import io.github.akolpako.jobscrawler.application.port.in.tracker.ApplicationAnchor;
import io.github.akolpako.jobscrawler.application.port.in.tracker.ApplicationPage;
import io.github.akolpako.jobscrawler.application.port.in.tracker.ApplicationQuery;
import io.github.akolpako.jobscrawler.application.port.in.tracker.ApplicationRegistration;
import io.github.akolpako.jobscrawler.application.port.in.tracker.ApplicationUpdate;
import io.github.akolpako.jobscrawler.application.port.in.tracker.Registration;
import io.github.akolpako.jobscrawler.application.port.in.tracker.TimelineEntry;
import io.github.akolpako.jobscrawler.application.port.in.tracker.UnknownApplicationException;
import io.github.akolpako.jobscrawler.application.port.in.vacancy.UnknownVacancyException;
import io.github.akolpako.jobscrawler.application.port.out.shared.ConcurrentUpdateException;
import io.github.akolpako.jobscrawler.application.port.out.shared.Paging;
import io.github.akolpako.jobscrawler.application.port.out.tracker.ApplicationRepository;
import io.github.akolpako.jobscrawler.application.shared.PipelineClock;
import io.github.akolpako.jobscrawler.domain.assertion.VacancyAssert;
import io.github.akolpako.jobscrawler.domain.company.Company;
import io.github.akolpako.jobscrawler.domain.fixture.ApplicationFixture;
import io.github.akolpako.jobscrawler.domain.fixture.CompanyFixture;
import io.github.akolpako.jobscrawler.domain.fixture.SettingsFixture;
import io.github.akolpako.jobscrawler.domain.fixture.VacancyFixture;
import io.github.akolpako.jobscrawler.domain.shared.IllegalTransitionException;
import io.github.akolpako.jobscrawler.domain.shared.InvalidValueException;
import io.github.akolpako.jobscrawler.domain.tracker.Application;
import io.github.akolpako.jobscrawler.domain.tracker.ApplicationEvent.Note;
import io.github.akolpako.jobscrawler.domain.tracker.ApplicationEvent.StatusChange;
import io.github.akolpako.jobscrawler.domain.tracker.ApplicationReminder;
import io.github.akolpako.jobscrawler.domain.tracker.ApplicationSegment;
import io.github.akolpako.jobscrawler.domain.tracker.ApplicationStatus;
import io.github.akolpako.jobscrawler.domain.vacancy.FileRef;
import io.github.akolpako.jobscrawler.domain.vacancy.Preparation;
import io.github.akolpako.jobscrawler.domain.vacancy.Vacancy;
import io.github.akolpako.jobscrawler.domain.vacancy.VacancyStatus;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Objects;
import java.util.stream.IntStream;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

class ApplicationServiceTest {

    private static final Instant LATE_EVENING_UTC = Instant.parse("2026-11-15T23:30:00Z");
    private static final LocalDate TODAY_IN_ZURICH = LocalDate.of(2026, 11, 16);
    private static final LocalDate SENT_2_OCT = LocalDate.of(2026, 10, 2);
    private static final String LINK = "https://example.org/job";
    private static final String NOTE = "/Users/me/CV/applys/BRISAGO/BRISAGO.md";
    private static final String MOVED_NOTE = "/Users/me/CV/applys/2026-11/BRISAGO/BRISAGO.md";
    private static final FileRef CV = new FileRef(FileRef.Kind.CV, "/Users/me/CV/applys/BRISAGO/CV.pdf");
    private static final FileRef MOVED_CV = new FileRef(FileRef.Kind.CV, "/Users/me/CV/applys/2026-11/BRISAGO/CV.pdf");
    private static final ApplicationUpdate INTERVIEW_ON_10_NOV = new ApplicationUpdate(
            new TimelineEntry(LocalDate.of(2026, 11, 10), ApplicationStatus.INTERVIEW, null),
            null,
            null,
            null,
            null,
            List.of());
    private static final ApplicationUpdate MOVED_PATHS =
            new ApplicationUpdate(null, null, null, null, MOVED_NOTE, List.of(MOVED_CV));

    private final FakeApplicationRepository applications = new FakeApplicationRepository();
    private final FakeCompanyRepository companies = new FakeCompanyRepository();
    private final FakeSettingsRepository settings = new FakeSettingsRepository();
    private final FakeVacancyRepository vacancies = new FakeVacancyRepository();
    private final ApplicationService service = serviceOver(applications);

    private ApplicationService serviceOver(ApplicationRepository repository) {
        return new ApplicationService(
                repository,
                companies,
                settings,
                vacancies,
                new PipelineClock(settings, new MutableClock(LATE_EVENING_UTC)));
    }

    private Company storedCompany() {
        settings.save(SettingsFixture.create().build());
        return companies.insert(CompanyFixture.create()
                .unsaved()
                .withName("BRISAGO AG")
                .withAliases("Brisago")
                .build());
    }

    private static ApplicationRegistration registration(
            String company, String role, @Nullable String link, @Nullable LocalDate appliedAt) {
        return new ApplicationRegistration(company, role, link, appliedAt, null, null, null, List.of());
    }

    private Application storedOutsidePipeline() {
        return applications.insert(ApplicationFixture.create()
                .outsidePipeline()
                .withCompany("Bergquell")
                .withRole("Engineer")
                .withLink(LINK)
                .withAppliedAt(SENT_2_OCT)
                .build());
    }

    private static ApplicationUpdate channel(String channel) {
        return new ApplicationUpdate(null, null, channel, null, null, List.of());
    }

    @Test
    void list_applications_newestFirst() {
        storedCompany();
        Registration older = service.register(registration("Bergquell", "Engineer", null, SENT_2_OCT));
        Registration newer = service.register(registration("BRISAGO", "Engineer", null, LocalDate.of(2026, 11, 2)));

        List<Application> listed = service.list();

        assertThat(listed).containsExactly(newer.application(), older.application());
    }

    @Nested
    class Register {

        @Test
        void noDate_appliedTodayInZurich() {
            storedCompany();

            Registration registered = service.register(registration("Unknown GmbH", "Engineer", LINK, null));

            assertThat(registered.application().appliedAt()).isEqualTo(TODAY_IN_ZURICH);
        }

        @Test
        void dateAfterToday_isRefused() {
            storedCompany();
            ApplicationRegistration tomorrow = registration("Bergquell", "Engineer", null, TODAY_IN_ZURICH.plusDays(1));

            assertThatThrownBy(() -> service.register(tomorrow))
                    .isInstanceOf(InvalidValueException.class)
                    .hasMessage("appliedAt cannot be after today (2026-11-16)");
        }

        @Test
        void nameWithoutSuffix_linksTheStoredCompany() {
            Company company = storedCompany();

            Registration registered = service.register(registration("BRISAGO", "Engineer", null, null));

            assertThat(registered.application().companyId()).isEqualTo(company.id());
        }

        @Test
        void alias_linksTheStoredCompany() {
            Company company = storedCompany();

            Registration registered = service.register(registration("brisago", "Engineer", null, null));

            assertThat(registered.application().companyId()).isEqualTo(company.id());
        }

        @Test
        void unknownCompany_storedWithoutCompany() {
            storedCompany();

            Registration registered = service.register(registration("Bergquell", "Engineer", null, SENT_2_OCT));

            assertThat(applications.findAll())
                    .containsExactly(ApplicationFixture.create()
                            .withId(registered.application().id())
                            .withCompany("Bergquell")
                            .withRole("Engineer")
                            .outsidePipeline()
                            .withAppliedAt(SENT_2_OCT)
                            .withVersion(0)
                            .build());
        }

        @Test
        void pathsChannelAndSalary_areStored() {
            storedCompany();

            Registration registered = service.register(new ApplicationRegistration(
                    "Bergquell", "Engineer", null, SENT_2_OCT, " LinkedIn ", "140000 CHF", NOTE, List.of(CV)));

            assertThat(registered)
                    .isEqualTo(new Registration(
                            ApplicationFixture.create()
                                    .withId("a1")
                                    .withCompany("Bergquell")
                                    .withRole("Engineer")
                                    .outsidePipeline()
                                    .withAppliedAt(SENT_2_OCT)
                                    .withChannel("LinkedIn")
                                    .withSalary("140000 CHF")
                                    .withNote(NOTE, CV)
                                    .withVersion(0)
                                    .build(),
                            false));
        }

        @Test
        void settingsNotConfigured_throws() {
            ApplicationRegistration registration = registration("Bergquell", "Engineer", null, null);

            assertThatThrownBy(() -> service.register(registration)).isInstanceOf(SettingsNotConfiguredException.class);
        }

        @Test
        void sameLink_returnsTheStoredOneUnchanged() {
            storedCompany();
            Application stored = storedOutsidePipeline();

            Registration registered = service.register(new ApplicationRegistration(
                    "Bergquell Inc",
                    "Developer",
                    "https://EXAMPLE.org/job/",
                    TODAY_IN_ZURICH,
                    "LinkedIn",
                    null,
                    NOTE,
                    List.of(CV)));

            assertThat(registered).isEqualTo(new Registration(stored, true));
            assertThat(applications.findAll()).containsExactly(stored);
        }

        @Test
        void sameCompanyRoleAndDay_returnsTheStoredOne() {
            storedCompany();
            Application stored = storedOutsidePipeline();

            Registration registered = service.register(registration("Bergquell", "Engineer", null, SENT_2_OCT));

            assertThat(registered).isEqualTo(new Registration(stored, true));
        }

        @Test
        void sameLinkAsAnApplicationOfThePipeline_returnsThatOne() {
            storedCompany();
            Application pipeline =
                    applications.insert(ApplicationFixture.create().build());

            Registration registered = service.register(registration(
                    "Example Post AG", "Engineer", "https://www.jobs.ch/en/vacancies/detail/example-1/", null));

            assertThat(registered).isEqualTo(new Registration(pipeline, true));
            assertThat(applications.findAll()).containsExactly(pipeline);
        }

        @Test
        void anotherInstanceRegistersFirst_returnsItsApplication() {
            storedCompany();
            ApplicationService racing = serviceOver(new AnotherInstanceRegistersFirst(applications));

            Registration registered = racing.register(registration("Bergquell", "Engineer", LINK, SENT_2_OCT));

            assertThat(registered)
                    .isEqualTo(new Registration(applications.findAll().getFirst(), true));
            assertThat(applications.findAll()).hasSize(1);
        }
    }

    @Nested
    class Update {

        @Test
        void eventAndFields_areRecorded() {
            Application stored = storedOutsidePipeline();
            ApplicationUpdate update = new ApplicationUpdate(
                    new TimelineEntry(LocalDate.of(2026, 11, 10), ApplicationStatus.INTERVIEW, "Line manager"),
                    LocalDate.of(2026, 10, 1),
                    "LinkedIn",
                    "140000 CHF",
                    NOTE,
                    List.of(CV));

            Application updated = service.update(stored.id(), update, 0L);

            assertThat(updated)
                    .isEqualTo(ApplicationFixture.create()
                            .withId("a1")
                            .outsidePipeline()
                            .withCompany("Bergquell")
                            .withRole("Engineer")
                            .withLink(LINK)
                            .withAppliedAt(LocalDate.of(2026, 10, 1))
                            .withChannel("LinkedIn")
                            .withSalary("140000 CHF")
                            .withNote(NOTE, CV)
                            .withEvents(new StatusChange(
                                    LocalDate.of(2026, 11, 10), ApplicationStatus.INTERVIEW, "Line manager"))
                            .withVersion(1)
                            .build());
        }

        @Test
        void eventWithoutDate_isDatedToday() {
            settings.save(SettingsFixture.create().withZone("Europe/Zurich").build());
            Application stored = storedOutsidePipeline();
            ApplicationUpdate update = new ApplicationUpdate(
                    new TimelineEntry(null, null, "Called the recruiter"), null, null, null, null, List.of());

            Application updated = service.update(stored.id(), update, null);

            assertThat(updated.events()).containsExactly(new Note(TODAY_IN_ZURICH, "Called the recruiter"));
        }

        @Test
        void blankChannel_erasesIt() {
            Application stored = applications.insert(ApplicationFixture.create()
                    .outsidePipeline()
                    .withChannel("LinkedIn")
                    .build());

            Application updated = service.update(stored.id(), channel(""), null);

            assertThat(updated.channel()).isNull();
        }

        @Test
        void fieldsLeftOut_stayAsStored() {
            Application stored = applications.insert(ApplicationFixture.create()
                    .outsidePipeline()
                    .withChannel("LinkedIn")
                    .withSalary("140000 CHF")
                    .withNote(NOTE, CV)
                    .build());

            Application updated = service.update(stored.id(), INTERVIEW_ON_10_NOV, null);

            assertThat(updated)
                    .extracting(Application::channel, Application::salary, Application::notePath, Application::files)
                    .containsExactly("LinkedIn", "140000 CHF", NOTE, List.of(CV));
        }

        @Test
        void unknownId_isRefused() {
            assertThatThrownBy(() -> service.update("a404", INTERVIEW_ON_10_NOV, null))
                    .isInstanceOf(UnknownApplicationException.class)
                    .hasMessage("Unknown application 'a404'");
        }

        @Test
        void versionNotStored_isRefused() {
            Application stored = storedOutsidePipeline();

            assertThatThrownBy(() -> service.update(stored.id(), INTERVIEW_ON_10_NOV, 5L))
                    .isInstanceOf(ConcurrentUpdateException.class)
                    .hasMessage("This application changed since it was read, or is gone.");
        }

        @Test
        void eventTheDomainRefuses_isRefused() {
            Application stored = storedOutsidePipeline();
            ApplicationUpdate offerBeforeSending = new ApplicationUpdate(
                    new TimelineEntry(LocalDate.of(2026, 9, 1), ApplicationStatus.OFFER, null),
                    null,
                    null,
                    null,
                    null,
                    List.of());

            assertThatThrownBy(() -> service.update(stored.id(), offerBeforeSending, null))
                    .isInstanceOf(InvalidValueException.class)
                    .hasMessage("An event cannot be dated before the application was sent (2026-10-02)");
        }

        @Nested
        class AnotherInstanceWritesFirst {

            private final ApplicationService racing = serviceOver(new AnotherInstanceWritesChannelFirst(applications));

            @Test
            void withVersion_isNotRepeated() {
                Application stored = storedOutsidePipeline();

                assertThatThrownBy(() -> racing.update(stored.id(), INTERVIEW_ON_10_NOV, 0L))
                        .isInstanceOf(ConcurrentUpdateException.class);
                assertThat(applications.findById("a1"))
                        .get()
                        .extracting(Application::channel, Application::status)
                        .containsExactly("Email", ApplicationStatus.APPLIED);
            }

            @Test
            void withoutVersion_isRepeatedOnTheStoredCopy() {
                Application stored = storedOutsidePipeline();

                Application updated = racing.update(stored.id(), INTERVIEW_ON_10_NOV, null);

                assertThat(updated)
                        .extracting(Application::channel, Application::status, Application::version)
                        .containsExactly("Email", ApplicationStatus.INTERVIEW, 2L);
            }
        }
    }

    @Nested
    class MovedPaths {

        private Application appliedTo(Vacancy vacancy) {
            return applications.insert(ApplicationFixture.create()
                    .withVacancyId(vacancy.id())
                    .withNote(NOTE, CV)
                    .build());
        }

        @Test
        void applicationOfThePipeline_movesThePreparation() {
            Vacancy vacancy = store(
                    vacancies,
                    VacancyFixture.create()
                            .withPreparation(new Preparation(VacancyFixture.DISCOVERED_AT, NOTE, List.of(CV)))
                            .decided(VacancyStatus.APPLIED));
            Application application = appliedTo(vacancy);

            service.update(application.id(), MOVED_PATHS, 0L);

            VacancyAssert.assertThat(vacancies.get(vacancy))
                    .hasStatus(VacancyStatus.APPLIED)
                    .hasPreparation(new Preparation(VacancyFixture.DISCOVERED_AT, MOVED_NOTE, List.of(MOVED_CV)));
        }

        @Test
        void vacancyWithoutPreparation_staysAsItIs() {
            Vacancy stored = store(vacancies, VacancyFixture.create().decided(VacancyStatus.APPLIED));
            Vacancy before = vacancies.get(stored);
            Application application = appliedTo(stored);

            service.update(application.id(), MOVED_PATHS, 0L);

            VacancyAssert.assertThat(vacancies.get(stored)).hasSameStateAs(before);
        }

        @Test
        void eventAlone_leavesTheVacancyAsItIs() {
            Vacancy stored = store(
                    vacancies,
                    VacancyFixture.create()
                            .withPreparation(new Preparation(VacancyFixture.DISCOVERED_AT, NOTE, List.of(CV)))
                            .decided(VacancyStatus.APPLIED));
            Vacancy before = vacancies.get(stored);
            Application application = appliedTo(stored);

            service.update(application.id(), INTERVIEW_ON_10_NOV, 0L);

            VacancyAssert.assertThat(vacancies.get(stored)).hasSameStateAs(before);
        }

        @Test
        void vacancyNoLongerApplied_isRefusedAfterTheApplicationIsWritten() {
            Vacancy vacancy = store(vacancies, VacancyFixture.create().decided(VacancyStatus.CLOSED));
            Application application = appliedTo(vacancy);

            assertThatThrownBy(() -> service.update(application.id(), MOVED_PATHS, 0L))
                    .isInstanceOf(IllegalTransitionException.class)
                    .hasMessage("The vacancy is Closed: its preparation is not moved.");
            assertThat(applications.findById("a1"))
                    .get()
                    .extracting(Application::notePath)
                    .isEqualTo(MOVED_NOTE);
        }

        @Test
        void vacancyGone_isRefused() {
            Application application = applications.insert(
                    ApplicationFixture.create().withVacancyId("vacancy-gone").build());

            assertThatThrownBy(() -> service.update(application.id(), MOVED_PATHS, 0L))
                    .isInstanceOf(UnknownVacancyException.class)
                    .hasMessage("Unknown vacancy 'vacancy-gone'");
        }
    }

    private static final class AnotherInstanceRegistersFirst extends ForwardingApplicationRepository {

        private final ApplicationRepository delegate;

        AnotherInstanceRegistersFirst(ApplicationRepository delegate) {
            super(delegate);
            this.delegate = delegate;
        }

        @Override
        public Application insert(Application application) {
            delegate.insert(ApplicationFixture.create()
                    .outsidePipeline()
                    .withCompany("Bergquell")
                    .withRole("Engineer")
                    .withLink(LINK)
                    .withAppliedAt(SENT_2_OCT)
                    .build());
            return super.insert(application);
        }
    }

    private static final class AnotherInstanceWritesChannelFirst extends ForwardingApplicationRepository {

        private final ApplicationRepository delegate;
        private boolean written;

        AnotherInstanceWritesChannelFirst(ApplicationRepository delegate) {
            super(delegate);
            this.delegate = delegate;
        }

        @Override
        public Application update(Application application) {
            if (!written) {
                written = true;
                String id = application.id();
                delegate.update(
                        delegate.findById(id == null ? "" : id).orElseThrow().withChannel("Email"));
            }
            return super.update(application);
        }
    }

    @Nested
    class Pages {

        private static final LocalDate SENT_10_NOV = LocalDate.of(2026, 11, 10);
        private static final LocalDate REJECTED_12_NOV = LocalDate.of(2026, 11, 12);

        private Application recent;
        private Application quiet;
        private Application rejected;

        private void storedThree() {
            recent = applications.insert(ApplicationFixture.create()
                    .withVacancyId("vacancy-recent")
                    .withCompany("BRISAGO AG")
                    .withRole("Backend Engineer")
                    .withLink(LINK + "/recent")
                    .withAppliedAt(SENT_10_NOV)
                    .build());
            quiet = applications.insert(ApplicationFixture.create()
                    .outsidePipeline()
                    .withCompany("Bergquell")
                    .withRole("Platform Engineer")
                    .withLink(LINK + "/quiet")
                    .withAppliedAt(SENT_2_OCT)
                    .build());
            rejected = applications.insert(ApplicationFixture.create()
                    .outsidePipeline()
                    .withCompany("Weitblick")
                    .withRole("Engineer")
                    .withLink(LINK + "/rejected")
                    .withAppliedAt(SENT_2_OCT.minusDays(1))
                    .withEvents(new StatusChange(REJECTED_12_NOV, ApplicationStatus.REJECTED, null))
                    .build());
        }

        private void storedSent(int count) {
            IntStream.rangeClosed(1, count)
                    .forEach(n -> applications.insert(ApplicationFixture.create()
                            .outsidePipeline()
                            .withRole("Engineer " + n)
                            .withLink(LINK + "/" + n)
                            .withAppliedAt(TODAY_IN_ZURICH.minusDays(n))
                            .build()));
        }

        private static ApplicationQuery query(
                ApplicationSegment segment, @Nullable String search, int page, @Nullable ApplicationAnchor around) {
            return new ApplicationQuery(segment, search, new Paging(page, 50), around);
        }

        private static ApplicationQuery all(int page) {
            return query(ApplicationSegment.ALL, null, page, null);
        }

        @Test
        void firstPage_51Stored_50OfThem() {
            storedSent(51);

            ApplicationPage page = service.page(all(0));

            assertThat(page.page().items())
                    .hasSize(50)
                    .first()
                    .extracting(Application::id)
                    .isEqualTo("a1");
            assertThat(page.page().total()).isEqualTo(51);
        }

        @Test
        void secondPage_51Stored_theLast() {
            storedSent(51);

            ApplicationPage page = service.page(all(1));

            assertThat(page.page().items()).extracting(Application::id).containsExactly("a51");
        }

        @Test
        void pageAfterTheEnd_emptyWithTotal() {
            storedSent(51);

            ApplicationPage page = service.page(all(5));

            assertThat(page.page().items()).isEmpty();
            assertThat(page.page().total()).isEqualTo(51);
        }

        @ParameterizedTest
        @CsvSource({"OPEN, a1 a2", "FOLLOW_UP, a2", "CLOSED, a3", "ALL, a1 a2 a3"})
        void segment_listsItsApplications(ApplicationSegment segment, String ids) {
            storedThree();

            ApplicationPage page = service.page(query(segment, null, 0, null));

            assertThat(page.page().items()).extracting(Application::id).containsExactly(ids.split(" "));
        }

        @ParameterizedTest
        @CsvSource({"brisago, a1", "PLATFORM, a2", "  engineer  , a1 a2 a3"})
        void search_companyOrRoleInAnyCase(String search, String ids) {
            storedThree();

            ApplicationPage page = service.page(query(ApplicationSegment.ALL, search, 0, null));

            assertThat(page.page().items()).extracting(Application::id).containsExactly(ids.split(" "));
            assertThat(page.search()).isEqualTo(search.strip());
        }

        @ParameterizedTest
        @ValueSource(strings = {"gelbe post", "ALTE POST"})
        void search_nameOrAliasOfTheStoredCompany(String search) {
            storedThree();
            Company renamed = companies.insert(CompanyFixture.create()
                    .unsaved()
                    .withName("Gelbe Post AG")
                    .withAliases("Alte Post AG")
                    .build());
            Application posted = applications.insert(ApplicationFixture.create()
                    .outsidePipeline()
                    .withCompany("Example AG")
                    .withCompanyId(Objects.requireNonNull(renamed.id()))
                    .withLink(LINK + "/renamed")
                    .build());

            ApplicationPage page = service.page(query(ApplicationSegment.ALL, search, 0, null));

            assertThat(page.page().items()).extracting(Application::id).containsExactly(posted.id());
        }

        @Test
        void blankSearch_none() {
            storedThree();

            ApplicationPage page = service.page(query(ApplicationSegment.ALL, " ", 0, null));

            assertThat(page.search()).isNull();
            assertThat(page.page().total()).isEqualTo(3);
        }

        @Test
        void numbers_ofAllApplicationsRegardlessOfSearch() {
            storedThree();

            ApplicationPage page = service.page(query(ApplicationSegment.OPEN, "nothing like it", 0, null));

            assertThat(page.page().total()).isZero();
            assertThat(page.segments())
                    .containsOnly(
                            entry(ApplicationSegment.OPEN, 2L),
                            entry(ApplicationSegment.FOLLOW_UP, 1L),
                            entry(ApplicationSegment.CLOSED, 1L),
                            entry(ApplicationSegment.ALL, 3L));
            assertThat(page.sentThisMonth()).isEqualTo(1);
            assertThat(page.statuses())
                    .containsOnly(
                            entry(ApplicationStatus.APPLIED, 2L),
                            entry(ApplicationStatus.INTERVIEW, 0L),
                            entry(ApplicationStatus.OFFER, 0L),
                            entry(ApplicationStatus.REJECTED, 1L),
                            entry(ApplicationStatus.WITHDRAWN, 0L),
                            entry(ApplicationStatus.NO_RESPONSE, 0L));
        }

        @Test
        void reminders_followUpSegmentSplitByWhatIsAsked() {
            storedThree();
            applications.insert(ApplicationFixture.create()
                    .outsidePipeline()
                    .withCompany("Talblick")
                    .withLink(LINK + "/unanswered")
                    .withAppliedAt(SENT_2_OCT)
                    .withEvents(new Note(SENT_2_OCT.plusDays(20), Application.FOLLOW_UP_SENT))
                    .build());

            ApplicationPage page = service.page(query(ApplicationSegment.CLOSED, "nothing like it", 0, null));

            assertThat(page.reminders())
                    .containsOnly(entry(ApplicationReminder.FOLLOW_UP, 1L), entry(ApplicationReminder.NO_ANSWER, 1L));
            assertThat(page.segments()).containsEntry(ApplicationSegment.FOLLOW_UP, 2L);
        }

        @Test
        void around_onLaterPage_thatPage() {
            storedSent(51);

            ApplicationPage page =
                    service.page(query(ApplicationSegment.ALL, null, 0, new ApplicationAnchor.ById("a51")));

            assertThat(page.page().paging().page()).isEqualTo(1);
            assertThat(page.page().items()).extracting(Application::id).containsExactly("a51");
            assertThat(page.selected()).isEqualTo("a51");
        }

        @Test
        void around_outsideSegment_all() {
            storedThree();

            ApplicationPage page =
                    service.page(query(ApplicationSegment.OPEN, null, 0, new ApplicationAnchor.ById(rejected.id())));

            assertThat(page.segment()).isEqualTo(ApplicationSegment.ALL);
            assertThat(page.page().items()).extracting(Application::id).containsExactly("a1", "a2", "a3");
            assertThat(page.selected()).isEqualTo("a3");
        }

        @Test
        void around_insideSegmentAndSearch_keepsThem() {
            storedThree();

            ApplicationPage page = service.page(
                    query(ApplicationSegment.OPEN, "bergquell", 0, new ApplicationAnchor.ById(quiet.id())));

            assertThat(page.segment()).isEqualTo(ApplicationSegment.OPEN);
            assertThat(page.search()).isEqualTo("bergquell");
            assertThat(page.page().items()).extracting(Application::id).containsExactly("a2");
        }

        @Test
        void around_outsideSearch_withoutSearch() {
            storedThree();

            ApplicationPage page =
                    service.page(query(ApplicationSegment.OPEN, "brisago", 0, new ApplicationAnchor.ById(quiet.id())));

            assertThat(page.search()).isNull();
            assertThat(page.segment()).isEqualTo(ApplicationSegment.OPEN);
            assertThat(page.page().items()).extracting(Application::id).containsExactly("a1", "a2");
        }

        @Test
        void around_unknownId_pageAskedWithoutSelection() {
            storedSent(51);

            ApplicationPage page =
                    service.page(query(ApplicationSegment.ALL, null, 1, new ApplicationAnchor.ById("unknown")));

            assertThat(page.page().paging().page()).isEqualTo(1);
            assertThat(page.selected()).isNull();
        }

        @Test
        void aroundVacancy_selectsItsApplication() {
            storedThree();

            ApplicationPage page = service.page(
                    query(ApplicationSegment.CLOSED, null, 0, new ApplicationAnchor.ByVacancy("vacancy-recent")));

            assertThat(page.selected()).isEqualTo(recent.id());
            assertThat(page.segment()).isEqualTo(ApplicationSegment.ALL);
        }
    }
}
