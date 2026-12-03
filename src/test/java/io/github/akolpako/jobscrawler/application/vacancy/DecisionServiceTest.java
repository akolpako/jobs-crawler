package io.github.akolpako.jobscrawler.application.vacancy;

import static io.github.akolpako.jobscrawler.application.fake.StoredVacancies.store;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.catchThrowable;
import static org.assertj.core.api.Assertions.tuple;

import io.github.akolpako.jobscrawler.application.fake.FakeApplicationRepository;
import io.github.akolpako.jobscrawler.application.fake.FakeCriteriaRepository;
import io.github.akolpako.jobscrawler.application.fake.FakeSettingsRepository;
import io.github.akolpako.jobscrawler.application.fake.FakeVacancyRepository;
import io.github.akolpako.jobscrawler.application.fake.ForwardingApplicationRepository;
import io.github.akolpako.jobscrawler.application.fake.MutableClock;
import io.github.akolpako.jobscrawler.application.port.in.vacancy.Decision;
import io.github.akolpako.jobscrawler.application.port.in.vacancy.OtherMarkInUse;
import io.github.akolpako.jobscrawler.application.port.in.vacancy.PreparationUpdate;
import io.github.akolpako.jobscrawler.application.port.in.vacancy.ReasonInUse;
import io.github.akolpako.jobscrawler.application.port.in.vacancy.UnknownVacancyException;
import io.github.akolpako.jobscrawler.application.shared.PipelineClock;
import io.github.akolpako.jobscrawler.domain.assertion.VacancyAssert;
import io.github.akolpako.jobscrawler.domain.evaluation.Band;
import io.github.akolpako.jobscrawler.domain.evaluation.Criteria.Mark;
import io.github.akolpako.jobscrawler.domain.evaluation.RejectReason;
import io.github.akolpako.jobscrawler.domain.fixture.ApplicationFixture;
import io.github.akolpako.jobscrawler.domain.fixture.CriteriaFixture;
import io.github.akolpako.jobscrawler.domain.fixture.CvCheckFixture;
import io.github.akolpako.jobscrawler.domain.fixture.Journeys;
import io.github.akolpako.jobscrawler.domain.fixture.VacancyFixture;
import io.github.akolpako.jobscrawler.domain.shared.Actor;
import io.github.akolpako.jobscrawler.domain.shared.IllegalTransitionException;
import io.github.akolpako.jobscrawler.domain.shared.InvalidValueException;
import io.github.akolpako.jobscrawler.domain.tracker.Application;
import io.github.akolpako.jobscrawler.domain.vacancy.DecisionNote;
import io.github.akolpako.jobscrawler.domain.vacancy.FileRef;
import io.github.akolpako.jobscrawler.domain.vacancy.Preparation;
import io.github.akolpako.jobscrawler.domain.vacancy.Vacancy;
import io.github.akolpako.jobscrawler.domain.vacancy.VacancyStatus;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class DecisionServiceTest {

    private static final Instant LATE_EVENING_UTC = Instant.parse("2026-11-15T23:30:00Z");
    private static final String NOTE = "/Users/me/vault/CV/applys/Example/Example_Engineer.md";
    private static final FileRef CV = new FileRef(FileRef.Kind.CV, "/Users/me/vault/CV/applys/Example/cv.pdf");

    private final Journeys journeys = new Journeys();
    private final FakeVacancyRepository vacancies = new FakeVacancyRepository();
    private final FakeApplicationRepository applications = new FakeApplicationRepository();
    private final FakeCriteriaRepository criteria = new FakeCriteriaRepository();
    private final MutableClock clock = new MutableClock(LATE_EVENING_UTC);
    private final PipelineClock pipelineClock = new PipelineClock(new FakeSettingsRepository(), clock);
    private final DecisionService service =
            new DecisionService(vacancies, applications, criteria, vacancies, pipelineClock);

    @BeforeEach
    void configure() {
        criteria.insert(CriteriaFixture.create().firstVersion(LATE_EVENING_UTC));
    }

    private void rejectedAgo(String key, Duration ago) {
        store(vacancies, journeys.discovered(LATE_EVENING_UTC.minus(ago)).rejected(key));
    }

    @Test
    void otherMarks_sameTextsOfLast30Days_countedMostFrequentFirst() {
        store(
                vacancies,
                VacancyFixture.create()
                        .withIdAndSource("a1")
                        .passed(1)
                        .withMarks(Mark.other("Start date unclear"))
                        .withEvaluatedAt(LATE_EVENING_UTC.minus(Duration.ofDays(1))));
        store(
                vacancies,
                VacancyFixture.create()
                        .withIdAndSource("a2")
                        .passed(1)
                        .withMarks(Mark.other("start date  UNCLEAR"))
                        .withEvaluatedAt(LATE_EVENING_UTC.minus(Duration.ofDays(2))));
        store(
                vacancies,
                VacancyFixture.create()
                        .withIdAndSource("a3")
                        .passed(1)
                        .withMarks(Mark.other("Team in Zurich or Bern?"))
                        .withEvaluatedAt(LATE_EVENING_UTC.minus(Duration.ofDays(3))));
        store(
                vacancies,
                VacancyFixture.create()
                        .withIdAndSource("a4")
                        .passed(1)
                        .withMarks(Mark.other("Team in Zurich or Bern?"))
                        .withEvaluatedAt(LATE_EVENING_UTC.minus(Duration.ofDays(31))));
        store(vacancies, VacancyFixture.create().withIdAndSource("a5").passed(1).withMarks(Mark.of("office")));

        assertThat(service.otherMarks())
                .containsExactly(
                        new OtherMarkInUse("Start date unclear", 2), new OtherMarkInUse("Team in Zurich or Bern?", 1));
    }

    @Test
    void otherMarks_none_isEmpty() {
        store(vacancies, VacancyFixture.create().rated(Band.GREEN, 1));

        assertThat(service.otherMarks()).isEmpty();
    }

    @Test
    void decide_shortlist_storesShortlistedByWhoDecided() {
        Vacancy vacancy = store(vacancies, VacancyFixture.create().rated(Band.GREEN, 1));

        service.decide(vacancy.id(), new Decision.Shortlist(), Actor.AGENT);

        VacancyAssert.assertThat(vacancies.get(vacancy))
                .hasLastChange(LATE_EVENING_UTC, VacancyStatus.NEW, VacancyStatus.SHORTLISTED, Actor.AGENT);
    }

    @Test
    void rejectReasons_noRejections_rejectingRulesThenMinusesThenOther() {
        assertThat(service.rejectReasons())
                .extracting(ReasonInUse::reason)
                .containsExactly(
                        new RejectReason("role", "Role"),
                        new RejectReason("level", "Level"),
                        new RejectReason("language", "Language"),
                        new RejectReason("minus_1", "Published ceiling below the target"),
                        new RejectReason("minus_2", "Consulting or body leasing"),
                        new RejectReason("minus_3", "Commute"),
                        new RejectReason("minus_4", "Full-stack with a large frontend share"),
                        new RejectReason("minus_5", "Company red flags in the last 12 months"),
                        RejectReason.other());
    }

    @Test
    void rejectReasons_recentRejections_mostUsedFirstOtherLast() {
        rejectedAgo("minus_2", Duration.ofDays(1));
        rejectedAgo("minus_2", Duration.ofDays(2));
        rejectedAgo("language", Duration.ofDays(3));
        rejectedAgo("other", Duration.ofDays(1));
        rejectedAgo("other", Duration.ofDays(2));
        rejectedAgo("other", Duration.ofDays(3));

        assertThat(service.rejectReasons())
                .extracting(use -> use.reason().key(), ReasonInUse::recent)
                .containsExactly(
                        tuple("minus_2", 2),
                        tuple("language", 1),
                        tuple("role", 0),
                        tuple("level", 0),
                        tuple("minus_1", 0),
                        tuple("minus_3", 0),
                        tuple("minus_4", 0),
                        tuple("minus_5", 0),
                        tuple("other", 3));
    }

    @Test
    void rejectReasons_rejectionsOlderThan30Days_keepCriteriaOrder() {
        rejectedAgo("minus_4", Duration.ofDays(31));

        assertThat(service.rejectReasons())
                .extracting(use -> use.reason().key())
                .startsWith("role", "level");
    }

    @Test
    void rejectReasons_beforeCriteria_onlyOther() {
        DecisionService unconfigured =
                new DecisionService(vacancies, applications, new FakeCriteriaRepository(), vacancies, pipelineClock);

        assertThat(unconfigured.rejectReasons()).containsExactly(new ReasonInUse(RejectReason.other(), 0));
    }

    @Test
    void decide_reject_storesKeyAndLabel() {
        Vacancy vacancy = store(vacancies, VacancyFixture.create().rated(Band.GREEN, 1));

        service.decide(vacancy.id(), new Decision.Reject("minus_2"), Actor.USER);

        VacancyAssert.assertThat(vacancies.get(vacancy)).isRejectedFor("minus_2", "Consulting or body leasing");
    }

    @Test
    void decide_rejectOther_storesIt() {
        Vacancy vacancy = store(vacancies, VacancyFixture.create().rated(Band.GREEN, 1));

        service.decide(vacancy.id(), new Decision.Reject("other"), Actor.USER);

        VacancyAssert.assertThat(vacancies.get(vacancy)).isRejectedFor("other", "Other");
    }

    @Test
    void decide_rejectUnknownReason_failsNamingTheKeys() {
        Vacancy vacancy = store(vacancies, VacancyFixture.create().rated(Band.GREEN, 1));

        assertThatThrownBy(() -> service.decide(vacancy.id(), new Decision.Reject("too far"), Actor.USER))
                .isInstanceOf(InvalidValueException.class)
                .hasMessage("Unknown reject reason 'too far', use one of: role, level, language, minus_1, minus_2, "
                        + "minus_3, minus_4, minus_5, other");
        VacancyAssert.assertThat(vacancies.get(vacancy)).hasStatus(VacancyStatus.NEW);
    }

    @Test
    void decide_rejectMinusTheCriteriaDoNotHave_failsNamingTheKeys() {
        Vacancy vacancy = store(vacancies, VacancyFixture.create().rated(Band.GREEN, 1));

        assertThatThrownBy(() -> service.decide(vacancy.id(), new Decision.Reject("minus_6"), Actor.USER))
                .isInstanceOf(InvalidValueException.class)
                .hasMessageStartingWith("Unknown reject reason 'minus_6'");
    }

    @Test
    void decide_rejectOtherBeforeCriteria_storesIt() {
        DecisionService unconfigured =
                new DecisionService(vacancies, applications, new FakeCriteriaRepository(), vacancies, pipelineClock);
        Vacancy vacancy = store(vacancies, VacancyFixture.create().rated(Band.GREEN, 1));

        unconfigured.decide(vacancy.id(), new Decision.Reject("other"), Actor.USER);

        VacancyAssert.assertThat(vacancies.get(vacancy)).isRejectedFor("other", "Other");
    }

    @Test
    void prepare_preparing_storesPreparingWithPaths() {
        Vacancy vacancy = store(vacancies, VacancyFixture.create().decided(VacancyStatus.SHORTLISTED));

        service.prepare(vacancy.id(), new PreparationUpdate(VacancyStatus.PREPARING, NOTE, List.of(CV)), Actor.AGENT);

        VacancyAssert.assertThat(vacancies.get(vacancy))
                .hasStatus(VacancyStatus.PREPARING)
                .hasPreparation(new Preparation(LATE_EVENING_UTC, NOTE, List.of(CV)));
    }

    @Test
    void prepare_prepared_storesPrepared() {
        Vacancy vacancy = store(
                vacancies,
                VacancyFixture.create()
                        .decided(VacancyStatus.PREPARING)
                        .withPreparation(new Preparation(LATE_EVENING_UTC, NOTE, List.of())));

        service.prepare(vacancy.id(), new PreparationUpdate(VacancyStatus.PREPARED, null, List.of(CV)), Actor.AGENT);

        VacancyAssert.assertThat(vacancies.get(vacancy))
                .hasStatus(VacancyStatus.PREPARED)
                .hasPreparation(new Preparation(LATE_EVENING_UTC, NOTE, List.of(CV)));
    }

    @Test
    void prepare_withCheck_storesItAtTheServersTime() {
        Vacancy vacancy = store(
                vacancies,
                VacancyFixture.create()
                        .decided(VacancyStatus.PREPARING)
                        .withPreparation(new Preparation(LATE_EVENING_UTC, NOTE, List.of(CvCheckFixture.CV))));

        service.prepare(
                vacancy.id(),
                new PreparationUpdate(
                        VacancyStatus.PREPARED,
                        null,
                        List.of(),
                        CvCheckFixture.parsed().result()),
                Actor.AGENT);

        VacancyAssert.assertThat(vacancies.get(vacancy))
                .hasStatus(VacancyStatus.PREPARED)
                .hasCvCheck(
                        CvCheckFixture.parsed().withCheckedAt(LATE_EVENING_UTC).build());
    }

    @Test
    void prepare_againWithoutCheck_keepsTheStoredOne() {
        Vacancy vacancy = store(
                vacancies,
                VacancyFixture.create()
                        .decided(VacancyStatus.PREPARING)
                        .withCvCheck(CvCheckFixture.wordsOnly().build()));

        service.prepare(
                vacancy.id(),
                new PreparationUpdate(VacancyStatus.PREPARED, NOTE, List.of(CvCheckFixture.CV)),
                Actor.AGENT);

        VacancyAssert.assertThat(vacancies.get(vacancy))
                .hasCvCheck(CvCheckFixture.wordsOnly().build());
    }

    @Test
    void prepare_filesWithoutTheCheckedCv_dropsTheCheck() {
        Vacancy vacancy = store(
                vacancies,
                VacancyFixture.create()
                        .decided(VacancyStatus.PREPARING)
                        .withCvCheck(CvCheckFixture.wordsOnly().build()));

        service.prepare(vacancy.id(), new PreparationUpdate(VacancyStatus.PREPARING, null, List.of(CV)), Actor.AGENT);

        VacancyAssert.assertThat(vacancies.get(vacancy))
                .hasPreparation(new Preparation(VacancyFixture.DISCOVERED_AT, null, List.of(CV)))
                .hasCvCheck(null);
    }

    @Test
    void prepare_checkOfAFileNotAmongTheCvFiles_throwsAndKeepsTheVacancy() {
        Vacancy vacancy = store(
                vacancies,
                VacancyFixture.create()
                        .decided(VacancyStatus.PREPARING)
                        .withPreparation(new Preparation(LATE_EVENING_UTC, NOTE, List.of(CV))));
        PreparationUpdate update = new PreparationUpdate(
                VacancyStatus.PREPARED, null, List.of(), CvCheckFixture.parsed().result());

        assertThatThrownBy(() -> service.prepare(vacancy.id(), update, Actor.AGENT))
                .isInstanceOf(InvalidValueException.class)
                .hasMessageContaining("is not a cv file of the preparation");
        VacancyAssert.assertThat(vacancies.get(vacancy))
                .hasStatus(VacancyStatus.PREPARING)
                .hasCvCheck(null);
    }

    @Test
    void decide_appliedAfterCheck_keepsTheCheckInThePreparation() {
        Vacancy vacancy = store(
                vacancies,
                VacancyFixture.create()
                        .decided(VacancyStatus.PREPARED)
                        .withCvCheck(CvCheckFixture.parsed().build()));

        service.decide(vacancy.id(), new Decision.Applied(), Actor.USER);

        VacancyAssert.assertThat(vacancies.get(vacancy))
                .hasStatus(VacancyStatus.APPLIED)
                .hasCvCheck(CvCheckFixture.parsed().build());
    }

    @Test
    void prepare_unknownVacancy_throws() {
        assertThatThrownBy(() -> service.prepare(
                        "nope", new PreparationUpdate(VacancyStatus.PREPARING, NOTE, List.of()), Actor.AGENT))
                .isInstanceOf(UnknownVacancyException.class);
    }

    @Test
    void decide_appliedAfterPreparation_copiesNoteAndFiles() {
        Vacancy vacancy = store(
                vacancies,
                VacancyFixture.create()
                        .decided(VacancyStatus.PREPARED)
                        .withPreparation(new Preparation(LATE_EVENING_UTC, NOTE, List.of(CV))));

        service.decide(vacancy.id(), new Decision.Applied(), Actor.USER);

        assertThat(applications.findAll())
                .singleElement()
                .extracting(Application::notePath, Application::files)
                .containsExactly(NOTE, List.of(CV));
    }

    @Test
    void decide_applied_storesApplied() {
        Vacancy vacancy = store(vacancies, VacancyFixture.create().decided(VacancyStatus.PREPARED));

        service.decide(vacancy.id(), new Decision.Applied(), Actor.USER);

        VacancyAssert.assertThat(vacancies.get(vacancy)).hasStatus(VacancyStatus.APPLIED);
    }

    @Test
    void decide_applied_recordsApplicationSentTodayInZurich() {
        Vacancy vacancy = store(
                vacancies,
                VacancyFixture.create()
                        .withCompany("company-1", "Example AG")
                        .withRole("Senior Java Engineer")
                        .decided(VacancyStatus.PREPARED));

        service.decide(vacancy.id(), new Decision.Applied(), Actor.USER);

        assertThat(applications.findAll())
                .singleElement()
                .usingRecursiveComparison()
                .ignoringFields("id")
                .isEqualTo(ApplicationFixture.create()
                        .withCompany("Example AG")
                        .withCompanyId("company-1")
                        .withRole("Senior Java Engineer")
                        .withVacancyId(vacancy.id())
                        .withLink("https://www.jobs.ch/en/vacancies/detail/" + vacancy.id() + "/")
                        .withAppliedAt(LocalDate.of(2026, 11, 16))
                        .withVersion(0)
                        .build());
    }

    @Test
    void decide_appliedToHiddenEmployer_recordsUnderHiddenEmployer() {
        Vacancy vacancy =
                store(vacancies, VacancyFixture.create().withCompany(null, null).decided(VacancyStatus.SHORTLISTED));

        service.decide(vacancy.id(), new Decision.Applied(), Actor.USER);

        assertThat(applications.findAll())
                .singleElement()
                .extracting(Application::company, Application::companyId)
                .containsExactly("Hidden employer", null);
    }

    @Test
    void decide_appliedAgain_recordsOneApplication() {
        Vacancy vacancy = store(vacancies, VacancyFixture.create().decided(VacancyStatus.PREPARED));
        service.decide(vacancy.id(), new Decision.Applied(), Actor.USER);

        service.decide(vacancy.id(), new Decision.Applied(), Actor.USER);

        assertThat(applications.findAll()).hasSize(1);
        assertThat(vacancies.get(vacancy).history())
                .filteredOn(change -> change.to() == VacancyStatus.APPLIED)
                .hasSize(1);
    }

    @Test
    void decide_appliedAgainAfterApplicationWasLost_recordsIt() {
        Vacancy vacancy = store(vacancies, VacancyFixture.create().decided(VacancyStatus.PREPARED));
        DecisionService failing =
                new DecisionService(vacancies, new ApplicationsDatabaseGone(), criteria, vacancies, pipelineClock);
        catchThrowable(() -> failing.decide(vacancy.id(), new Decision.Applied(), Actor.USER));

        service.decide(vacancy.id(), new Decision.Applied(), Actor.USER);

        assertThat(applications.findByVacancyId(vacancy.id())).isPresent();
    }

    @Test
    void decide_backToReviewRejected_storesNewWithoutReason() {
        Vacancy vacancy = store(vacancies, VacancyFixture.create().rated(Band.GREEN, 1));
        service.decide(vacancy.id(), new Decision.Reject("minus_2"), Actor.USER);

        service.decide(vacancy.id(), new Decision.BackToReview(), Actor.USER);

        VacancyAssert.assertThat(vacancies.get(vacancy))
                .hasLastChange(LATE_EVENING_UTC, VacancyStatus.REJECTED, VacancyStatus.NEW, Actor.USER);
        assertThat(service.rejectReasons()).extracting(ReasonInUse::recent).containsOnly(0);
    }

    @Test
    void decide_returnFilteredToQueue_storesFetched() {
        Vacancy vacancy = store(vacancies, VacancyFixture.create().filteredBy("language", "German C1", 1));

        service.decide(vacancy.id(), new Decision.ReturnToQueue(), Actor.USER);

        VacancyAssert.assertThat(vacancies.get(vacancy)).hasStatus(VacancyStatus.FETCHED);
    }

    @Test
    void decide_returnRatedToQueue_throws() {
        Vacancy vacancy = store(vacancies, VacancyFixture.create().rated(Band.GREEN, 1));

        assertThatThrownBy(() -> service.decide(vacancy.id(), new Decision.ReturnToQueue(), Actor.USER))
                .isInstanceOf(IllegalTransitionException.class);
    }

    @Test
    void decide_notAllowedInStatus_storesNothing() {
        Vacancy vacancy = store(vacancies, VacancyFixture.create().passed(1));

        catchThrowable(() -> service.decide(vacancy.id(), new Decision.Applied(), Actor.USER));

        VacancyAssert.assertThat(vacancies.get(vacancy)).hasStatus(VacancyStatus.PASSED);
        assertThat(applications.findAll()).isEmpty();
    }

    @Test
    void decide_unknownVacancy_throws() {
        assertThatThrownBy(() -> service.decide("v9", new Decision.Shortlist(), Actor.USER))
                .isInstanceOf(UnknownVacancyException.class);
    }

    @Test
    void addNote_rejectedVacancy_keepsNoteAndStatus() {
        Vacancy vacancy = store(
                vacancies,
                VacancyFixture.create().withLegacyRejectReason("consulting").decided(VacancyStatus.REJECTED));

        service.addNote(vacancy.id(), "Ask again in spring");

        assertThat(vacancies.get(vacancy).decisions())
                .containsExactly(new DecisionNote(LATE_EVENING_UTC, "Ask again in spring"));
        VacancyAssert.assertThat(vacancies.get(vacancy)).hasStatus(VacancyStatus.REJECTED);
    }

    @Test
    void addNote_blankNote_throws() {
        Vacancy vacancy = store(vacancies, VacancyFixture.create().rated(Band.GREEN, 1));

        assertThatThrownBy(() -> service.addNote(vacancy.id(), " ")).isInstanceOf(InvalidValueException.class);
    }

    @Test
    void addNote_unknownVacancy_throws() {
        assertThatThrownBy(() -> service.addNote("v9", "Note")).isInstanceOf(UnknownVacancyException.class);
    }

    @Test
    void watch_ratedNew_storesItWatched() {
        Vacancy vacancy = store(vacancies, VacancyFixture.create().rated(Band.GREEN, 1));

        service.watch(vacancy.id(), true);

        VacancyAssert.assertThat(vacancies.get(vacancy)).isWatched().hasStatus(VacancyStatus.NEW);
    }

    @Test
    void watch_off_storesItNotWatched() {
        Vacancy vacancy =
                store(vacancies, VacancyFixture.create().rated(Band.GREEN, 1).watched());

        service.watch(vacancy.id(), false);

        VacancyAssert.assertThat(vacancies.get(vacancy)).isNotWatched();
    }

    @Test
    void watch_offOnVacancyOfWatchedCompany_storesItNotWatched() {
        Vacancy vacancy = store(
                vacancies,
                VacancyFixture.create()
                        .withCompany("company-1", "Watched AG")
                        .rated(Band.YELLOW, 1)
                        .watched());

        service.watch(vacancy.id(), false);

        VacancyAssert.assertThat(vacancies.get(vacancy)).isNotWatched().hasStatus(VacancyStatus.NEW);
    }

    @Test
    void watch_shortlisted_throws() {
        Vacancy vacancy = store(vacancies, VacancyFixture.create().decided(VacancyStatus.SHORTLISTED));

        assertThatThrownBy(() -> service.watch(vacancy.id(), true)).isInstanceOf(IllegalTransitionException.class);
    }

    @Test
    void watch_unknownVacancy_throws() {
        assertThatThrownBy(() -> service.watch("v9", true)).isInstanceOf(UnknownVacancyException.class);
    }

    private static final class ApplicationsDatabaseGone extends ForwardingApplicationRepository {

        ApplicationsDatabaseGone() {
            super(new FakeApplicationRepository());
        }

        @Override
        public Application insert(Application application) {
            throw new IllegalStateException("database is gone");
        }
    }
}
