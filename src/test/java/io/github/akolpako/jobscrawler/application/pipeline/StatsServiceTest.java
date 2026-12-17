package io.github.akolpako.jobscrawler.application.pipeline;

import static io.github.akolpako.jobscrawler.application.fake.StoredVacancies.store;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import io.github.akolpako.jobscrawler.application.fake.FakeApplicationRepository;
import io.github.akolpako.jobscrawler.application.fake.FakeSettingsRepository;
import io.github.akolpako.jobscrawler.application.fake.FakeVacancyRepository;
import io.github.akolpako.jobscrawler.application.fake.MutableClock;
import io.github.akolpako.jobscrawler.application.port.in.pipeline.Stats;
import io.github.akolpako.jobscrawler.application.port.in.pipeline.Stats.Funnel;
import io.github.akolpako.jobscrawler.application.port.in.pipeline.Stats.Reason;
import io.github.akolpako.jobscrawler.application.shared.PipelineClock;
import io.github.akolpako.jobscrawler.domain.config.TitleRules;
import io.github.akolpako.jobscrawler.domain.evaluation.Band;
import io.github.akolpako.jobscrawler.domain.evaluation.RejectReason;
import io.github.akolpako.jobscrawler.domain.fixture.ApplicationFixture;
import io.github.akolpako.jobscrawler.domain.fixture.Journey;
import io.github.akolpako.jobscrawler.domain.fixture.Journeys;
import io.github.akolpako.jobscrawler.domain.fixture.SettingsFixture;
import io.github.akolpako.jobscrawler.domain.fixture.VacancyFixture;
import io.github.akolpako.jobscrawler.domain.shared.InvalidValueException;
import io.github.akolpako.jobscrawler.domain.tracker.Application;
import io.github.akolpako.jobscrawler.domain.tracker.ApplicationEvent.StatusChange;
import io.github.akolpako.jobscrawler.domain.tracker.ApplicationStatus;
import io.github.akolpako.jobscrawler.domain.vacancy.VacancyStatus;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import org.junit.jupiter.api.Test;

class StatsServiceTest {

    private static final LocalDate MONDAY_9_NOV = LocalDate.of(2026, 11, 9);
    private static final LocalDate TUESDAY_10_NOV = LocalDate.of(2026, 11, 10);
    private static final LocalDate SUNDAY_15_NOV = LocalDate.of(2026, 11, 15);
    private static final Instant IN_WEEK = Instant.parse("2026-11-10T08:00:00Z");
    private static final Instant BEFORE = Instant.parse("2026-11-01T08:00:00Z");
    private static final Instant AFTER = Instant.parse("2026-11-16T08:00:00Z");
    private static final Instant ONE_AM_9_NOV_AUCKLAND = Instant.parse("2026-11-08T12:00:00Z");

    private final Journeys journeys = new Journeys();
    private final FakeVacancyRepository vacancies = new FakeVacancyRepository();
    private final FakeApplicationRepository applications = new FakeApplicationRepository();
    private final FakeSettingsRepository settings = new FakeSettingsRepository();
    private final StatsService service =
            new StatsService(vacancies, applications, new PipelineClock(settings, new MutableClock(IN_WEEK)));

    private void foundThisWeekInEveryStatus() {
        store(vacancies, journeys.discovered(IN_WEEK));
        store(vacancies, journeys.discovered("Junior Software Engineer", "company-1", "Example AG", IN_WEEK));
        store(vacancies, journeys.discovered(IN_WEEK).companyBlocked());
        store(vacancies, journeys.discovered(IN_WEEK).fetched());
        store(vacancies, journeys.discovered(IN_WEEK).passed());
        store(vacancies, journeys.discovered(IN_WEEK).filtered("language"));
        store(vacancies, journeys.discovered(IN_WEEK).rated(Band.GREEN));
        store(vacancies, journeys.discovered(IN_WEEK).shortlisted());
        store(vacancies, journeys.discovered(IN_WEEK).preparing());
        store(vacancies, journeys.discovered(IN_WEEK).prepared());
        store(vacancies, journeys.discovered(IN_WEEK).applied());
        store(vacancies, journeys.discovered(IN_WEEK).rejected("consulting"));
        store(vacancies, journeys.discovered(IN_WEEK).rated(Band.YELLOW).closed());
        store(vacancies, journeys.discovered(IN_WEEK).merged("vacancy-1"));
    }

    @Test
    void stats_everyStatusFoundThisWeek_countsEveryStep() {
        foundThisWeekInEveryStatus();
        assertThat(vacancies.findAllTraces())
                .extracting(trace -> trace.status())
                .containsAll(List.of(VacancyStatus.values()));

        Stats stats = service.stats(MONDAY_9_NOV, SUNDAY_15_NOV);

        assertThat(stats)
                .extracting(
                        Stats::found,
                        Stats::merged,
                        Stats::fetched,
                        Stats::passedFilters,
                        Stats::filteredOut,
                        Stats::shortlisted,
                        Stats::rejected)
                .containsExactly(13, 1, 10, 8, 1, 4, 1);
        assertThat(stats.funnel()).isEqualTo(new Funnel(13, 12, 10, 8, 4, 1));
        assertThat(stats.rejectReasons()).containsExactly(new Reason("consulting", "Consulting", 1));
    }

    @Test
    void stats_filteredByCard_countsApartFromThoseFilteredByTheirText() {
        store(
                vacancies,
                VacancyFixture.create().withDiscoveredAt(IN_WEEK).filteredByCard("role", "Software Engineer", 1));
        store(
                vacancies,
                VacancyFixture.create().withDiscoveredAt(BEFORE).filteredByCard("role", "Software Engineer", 1));
        store(vacancies, journeys.discovered(IN_WEEK).filtered("language"));
        store(vacancies, journeys.discovered(IN_WEEK).companyBlocked());

        Stats stats = service.stats(MONDAY_9_NOV, SUNDAY_15_NOV);

        assertThat(stats)
                .extracting(Stats::cardFiltered, Stats::filteredOut, Stats::fetched)
                .containsExactly(1, 1, 1);
    }

    @Test
    void stats_mergedFoundBeforePeriod_isNotCounted() {
        store(vacancies, journeys.discovered(BEFORE).merged("vacancy-1"));

        Stats stats = service.stats(MONDAY_9_NOV, SUNDAY_15_NOV);

        assertThat(stats)
                .extracting(Stats::found, Stats::merged, Stats::fetched)
                .containsExactly(0, 0, 0);
    }

    @Test
    void stats_splitAfterMerge_countsAsFoundAndFetched() {
        store(vacancies, journeys.discovered(IN_WEEK).merged("vacancy-1").split());

        Stats stats = service.stats(MONDAY_9_NOV, SUNDAY_15_NOV);

        assertThat(stats)
                .extracting(Stats::found, Stats::merged, Stats::fetched)
                .containsExactly(1, 0, 1);
    }

    @Test
    void stats_zoneOfSettingsAheadOfUtc_countsItsFirstDay() {
        settings.replace(SettingsFixture.create().withZone("Pacific/Auckland").build());
        store(vacancies, journeys.discovered(ONE_AM_9_NOV_AUCKLAND));

        Stats stats = service.stats(MONDAY_9_NOV, SUNDAY_15_NOV);

        assertThat(stats.found()).isEqualTo(1);
    }

    @Test
    void stats_stepsOutsideThePeriod_areNotCounted() {
        store(vacancies, journeys.discovered(BEFORE).fetched().at(IN_WEEK).passed());
        store(
                vacancies,
                journeys.discovered(IN_WEEK).rated(Band.GREEN).at(AFTER).shortlisted());

        Stats stats = service.stats(MONDAY_9_NOV, SUNDAY_15_NOV);

        assertThat(stats)
                .extracting(Stats::found, Stats::fetched, Stats::passedFilters, Stats::shortlisted)
                .containsExactly(1, 1, 2, 0);
    }

    @Test
    void stats_decisionsTakenBack_areNotCounted() {
        store(vacancies, journeys.discovered(IN_WEEK).shortlisted().backToReview());
        store(vacancies, journeys.discovered(IN_WEEK).rejected("consulting").backToReview());
        store(
                vacancies,
                journeys.discovered(IN_WEEK).rejected("salary").backToReview().shortlisted());

        Stats stats = service.stats(MONDAY_9_NOV, SUNDAY_15_NOV);

        assertThat(stats).extracting(Stats::shortlisted, Stats::rejected).containsExactly(1, 0);
        assertThat(stats.funnel().shortlisted()).isEqualTo(1);
        assertThat(stats.rejectReasons()).isEmpty();
    }

    @Test
    void stats_funnel_followsVacanciesFoundInPeriodUntilNow() {
        store(vacancies, journeys.discovered(IN_WEEK).fetched().at(AFTER).passed());
        store(vacancies, journeys.discovered(BEFORE).passed());

        assertThat(service.stats(MONDAY_9_NOV, SUNDAY_15_NOV).funnel()).isEqualTo(new Funnel(1, 1, 1, 1, 0, 0));
    }

    @Test
    void stats_titleRejectedThenPassing_countsPassedTitle() {
        Journey journey = journeys.discovered("Junior Software Engineer", "company-1", "Example AG", IN_WEEK);
        journey.vacancy()
                .reconsiderTitle(new TitleRules(List.of("engineer"), List.of(), List.of()), IN_WEEK.plusSeconds(3600));
        store(vacancies, journey);

        assertThat(service.stats(MONDAY_9_NOV, SUNDAY_15_NOV).funnel().passedTitle())
                .isEqualTo(1);
    }

    @Test
    void stats_dayEnds_inZurichTime() {
        store(vacancies, journeys.discovered(Instant.parse("2026-11-15T22:59:00Z")));
        store(vacancies, journeys.discovered(Instant.parse("2026-11-15T23:00:00Z")));
        store(vacancies, journeys.discovered(Instant.parse("2026-11-08T22:59:00Z")));
        store(vacancies, journeys.discovered(Instant.parse("2026-11-08T23:00:00Z")));

        assertThat(service.stats(MONDAY_9_NOV, SUNDAY_15_NOV).found()).isEqualTo(2);
    }

    @Test
    void stats_rejectReasons_mostFrequentFirst() {
        store(vacancies, journeys.discovered(IN_WEEK).rejected("salary"));
        store(vacancies, journeys.discovered(IN_WEEK).rejected("consulting"));
        store(vacancies, journeys.discovered(IN_WEEK).rejected("consulting"));
        store(vacancies, journeys.discovered(BEFORE).rejected("commute"));

        assertThat(service.stats(MONDAY_9_NOV, SUNDAY_15_NOV).rejectReasons())
                .containsExactly(new Reason("consulting", "Consulting", 2), new Reason("salary", "Salary", 1));
    }

    @Test
    void stats_rejectReasonRelabelled_showsLatestLabel() {
        store(vacancies, journeys.discovered(IN_WEEK).rejected(new RejectReason("minus_2", "Consulting")));
        store(
                vacancies,
                journeys.discovered(IN_WEEK.plusSeconds(3600)).rejected(new RejectReason("minus_2", "Body leasing")));

        assertThat(service.stats(MONDAY_9_NOV, SUNDAY_15_NOV).rejectReasons())
                .containsExactly(new Reason("minus_2", "Body leasing", 2));
    }

    @Test
    void stats_rejectedBeforeLabels_showsKeyInWords() {
        store(
                vacancies,
                VacancyFixture.create()
                        .withDiscoveredAt(IN_WEEK)
                        .withLegacyRejectReason("too_far")
                        .decided(VacancyStatus.REJECTED));

        assertThat(service.stats(MONDAY_9_NOV, SUNDAY_15_NOV).rejectReasons())
                .containsExactly(new Reason("too_far", "Too far", 1));
    }

    @Test
    void stats_applications_countsPeriodAndTotal() {
        applications.insert(
                ApplicationFixture.create().withAppliedAt(MONDAY_9_NOV).build());
        applications.insert(ApplicationFixture.create()
                .outsidePipeline()
                .withAppliedAt(SUNDAY_15_NOV)
                .build());
        applications.insert(ApplicationFixture.create()
                .withVacancyId("vacancy-2")
                .withAppliedAt(SUNDAY_15_NOV.plusDays(1))
                .build());

        Stats stats = service.stats(MONDAY_9_NOV, SUNDAY_15_NOV);

        assertThat(stats).extracting(Stats::applied, Stats::appliedTotal).containsExactly(2, 3);
    }

    @Test
    void stats_appliedAtMovedIntoThePeriod_countsTheApplicationThere() {
        Application stored = applications.insert(ApplicationFixture.create()
                .withAppliedAt(LocalDate.of(2026, 11, 2))
                .build());
        applications.update(stored.withAppliedAt(MONDAY_9_NOV, TUESDAY_10_NOV));

        Stats stats = service.stats(MONDAY_9_NOV, SUNDAY_15_NOV);

        assertThat(stats).extracting(Stats::applied, Stats::appliedTotal).containsExactly(1, 1);
    }

    @Test
    void stats_appliedAtMovedOutOfThePeriod_countsTheApplicationNoMore() {
        Application stored = applications.insert(
                ApplicationFixture.create().withAppliedAt(MONDAY_9_NOV).build());
        applications.update(stored.withAppliedAt(LocalDate.of(2026, 11, 2), TUESDAY_10_NOV));

        Stats stats = service.stats(MONDAY_9_NOV, SUNDAY_15_NOV);

        assertThat(stats).extracting(Stats::applied, Stats::appliedTotal).containsExactly(0, 1);
    }

    @Test
    void stats_rejectedApplication_isStillCounted() {
        applications.insert(ApplicationFixture.create()
                .withAppliedAt(MONDAY_9_NOV)
                .withEvents(new StatusChange(TUESDAY_10_NOV, ApplicationStatus.REJECTED, null))
                .build());

        Stats stats = service.stats(MONDAY_9_NOV, SUNDAY_15_NOV);

        assertThat(stats).extracting(Stats::applied, Stats::appliedTotal).containsExactly(1, 1);
    }

    @Test
    void stats_nothingStored_isZero() {
        Stats stats = service.stats(MONDAY_9_NOV, SUNDAY_15_NOV);

        assertThat(stats.found()).isZero();
        assertThat(stats.funnel()).isEqualTo(new Funnel(0, 0, 0, 0, 0, 0));
        assertThat(stats.rejectReasons()).isEmpty();
    }

    @Test
    void stats_fromAfterTo_throws() {
        assertThatThrownBy(() -> service.stats(SUNDAY_15_NOV, MONDAY_9_NOV)).isInstanceOf(InvalidValueException.class);
    }
}
