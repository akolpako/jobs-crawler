package io.github.akolpako.jobscrawler.application.collect;

import io.github.akolpako.jobscrawler.application.fake.SourceRequestsAssert;
import io.github.akolpako.jobscrawler.application.fake.StoredVacancies;
import io.github.akolpako.jobscrawler.application.port.in.collect.CollectCommand;
import io.github.akolpako.jobscrawler.domain.assertion.RunsAssert;
import io.github.akolpako.jobscrawler.domain.assertion.VacancyAssert;
import io.github.akolpako.jobscrawler.domain.fixture.RunFixture;
import io.github.akolpako.jobscrawler.domain.fixture.VacancyFixture;
import io.github.akolpako.jobscrawler.domain.run.RunMark;
import io.github.akolpako.jobscrawler.domain.vacancy.ClosedReason;
import io.github.akolpako.jobscrawler.domain.vacancy.Vacancy;
import io.github.akolpako.jobscrawler.domain.vacancy.VacancyStatus;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Set;
import java.util.stream.IntStream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

class CollectServiceUnseenTest extends CollectHarness {

    private static final Instant DAY_32 = NOW.plus(Duration.ofDays(32));
    private static final String TEXT = "Java and Spring.";

    private Vacancy waitingForText() {
        return StoredVacancies.store(vacancies, VacancyFixture.create().discovered());
    }

    private void searchedDaily(String source, int days, RunMark... marks) {
        IntStream.rangeClosed(1, days)
                .mapToObj(day -> NOW.plus(Duration.ofDays(day)))
                .forEach(startedAt -> runs.insert(RunFixture.collect()
                        .withSource(source)
                        .withMarks(marks)
                        .startedAt(startedAt)
                        .succeededAt(startedAt.plusSeconds(60))
                        .build()));
    }

    private void searchedWeekly(int weeks) {
        IntStream.rangeClosed(1, weeks)
                .mapToObj(week -> NOW.plus(Duration.ofDays(7L * week)))
                .forEach(startedAt -> runs.insert(RunFixture.collect()
                        .startedAt(startedAt)
                        .succeededAt(startedAt.plusSeconds(60))
                        .build()));
    }

    @Test
    void start_noSearchShowedItForThirtyDays_closesItAsUnseen() {
        Vacancy vacancy = waitingForText();
        searchedDaily("jobsch", 31);

        List<String> runIds = serviceAt(DAY_32).start(CollectCommand.ALL);

        VacancyAssert.assertThat(vacancies.get(vacancy)).isClosedFor(ClosedReason.UNSEEN);
        RunsAssert.assertThat(runsOf(runIds))
                .singleElement()
                .extracting(run -> run.counters().closed())
                .isEqualTo(1);
    }

    @Test
    void start_closingUnseen_sendsNoRequestForIt() {
        waitingForText();
        searchedDaily("jobsch", 31);

        serviceAt(DAY_32).start(CollectCommand.ALL);

        SourceRequestsAssert.assertThat(jobsch).hasRequests("search java 0");
    }

    @Test
    void start_fewerThanThirtyDaysOfSearches_keepsItInTheQueue() {
        Vacancy vacancy = waitingForText();
        jobsch.withText("v1", TEXT);
        searchedDaily("jobsch", 29);

        serviceAt(DAY_32).start(CollectCommand.ALL);

        VacancyAssert.assertThat(vacancies.get(vacancy)).hasStatus(VacancyStatus.FETCHED);
    }

    @Test
    void start_sourceSearchedOnlyWeekly_countsAtMostThreeDaysPerSearch() {
        Vacancy vacancy = waitingForText();
        jobsch.withText("v1", TEXT);
        searchedWeekly(4);

        serviceAt(DAY_32).start(CollectCommand.ALL);

        VacancyAssert.assertThat(vacancies.get(vacancy)).hasStatus(VacancyStatus.FETCHED);
    }

    @ParameterizedTest
    @EnumSource(
            value = RunMark.class,
            names = {"EMPTY", "STOPPED"})
    void start_searchesDidNotComplete_keepsItInTheQueue(RunMark mark) {
        Vacancy vacancy = waitingForText();
        jobsch.withText("v1", TEXT);
        searchedDaily("jobsch", 31, mark);

        serviceAt(DAY_32).start(CollectCommand.ALL);

        VacancyAssert.assertThat(vacancies.get(vacancy)).hasStatus(VacancyStatus.FETCHED);
    }

    @Test
    void start_searchesStoppedAtPageCap_closesItAsUnseen() {
        Vacancy vacancy = waitingForText();
        searchedDaily("jobsch", 31, RunMark.PAGE_CAP);

        serviceAt(DAY_32).start(CollectCommand.ALL);

        VacancyAssert.assertThat(vacancies.get(vacancy)).isClosedFor(ClosedReason.UNSEEN);
    }

    @Test
    void start_anotherSourceSawItLately_keepsItInTheQueue() {
        Vacancy vacancy = StoredVacancies.store(
                vacancies, VacancyFixture.create().discovered().alsoOn("swissdevjobs", "s1"));
        vacancies.markSeen("swissdevjobs", Set.of("s1"), DAY_32.minus(Duration.ofDays(5)));
        jobsch.withText("v1", TEXT);
        searchedDaily("jobsch", 31);
        searchedDaily("swissdevjobs", 31);

        serviceAt(DAY_32).start(CollectCommand.ALL);

        VacancyAssert.assertThat(vacancies.get(vacancy)).hasStatus(VacancyStatus.FETCHED);
    }

    @Test
    void start_everySourceStoppedShowingIt_closesIt() {
        Vacancy vacancy = StoredVacancies.store(
                vacancies, VacancyFixture.create().discovered().alsoOn("swissdevjobs", "s1"));
        searchedDaily("jobsch", 31);
        searchedDaily("swissdevjobs", 31);

        serviceAt(DAY_32).start(CollectCommand.ALL);

        VacancyAssert.assertThat(vacancies.get(vacancy)).isClosedFor(ClosedReason.UNSEEN);
    }

    @Test
    void start_vacancyWithText_isNotClosedUnseen() {
        Vacancy vacancy =
                StoredVacancies.store(vacancies, VacancyFixture.create().fetched());
        searchedDaily("jobsch", 31);

        serviceAt(DAY_32).start(CollectCommand.ALL);

        VacancyAssert.assertThat(vacancies.get(vacancy)).hasStatus(VacancyStatus.FETCHED);
    }

    @Test
    void start_dryRun_closesNothing() {
        Vacancy vacancy = waitingForText();
        searchedDaily("jobsch", 31);

        serviceAt(DAY_32).start(DRY_RUN);

        VacancyAssert.assertThat(vacancies.get(vacancy)).hasStatus(VacancyStatus.DISCOVERED);
    }

    @Test
    void start_closedUnseenShownAgain_waitsForItsTextAgain() {
        Vacancy vacancy =
                StoredVacancies.store(vacancies, VacancyFixture.create().closedUnseen());
        jobsch.withPages("java", List.of(card("v1"))).withText("v1", TEXT);

        serviceAt(DAY_32).start(CollectCommand.ALL);

        VacancyAssert.assertThat(vacancies.get(vacancy))
                .hasStatus(VacancyStatus.FETCHED)
                .hasText(TEXT);
    }

    @Test
    void start_closedUnseenShownAgainInDryRun_staysClosed() {
        Vacancy vacancy =
                StoredVacancies.store(vacancies, VacancyFixture.create().closedUnseen());
        jobsch.withPages("java", List.of(card("v1")));

        serviceAt(DAY_32).start(DRY_RUN);

        VacancyAssert.assertThat(vacancies.get(vacancy)).isClosedFor(ClosedReason.UNSEEN);
    }

    @Test
    void start_takenDownShownAgain_staysClosed() {
        Vacancy vacancy =
                StoredVacancies.store(vacancies, VacancyFixture.create().closedBeforeText());
        jobsch.withPages("java", List.of(card("v1"))).withText("v1", TEXT);

        serviceAt(DAY_32).start(CollectCommand.ALL);

        VacancyAssert.assertThat(vacancies.get(vacancy)).isClosedFor(ClosedReason.TAKEN_DOWN);
    }
}
