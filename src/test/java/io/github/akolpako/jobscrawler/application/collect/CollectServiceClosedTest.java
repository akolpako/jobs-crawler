package io.github.akolpako.jobscrawler.application.collect;

import static org.assertj.core.api.Assertions.assertThat;

import io.github.akolpako.jobscrawler.application.fake.SourceRequestsAssert;
import io.github.akolpako.jobscrawler.application.fake.StoredVacancies;
import io.github.akolpako.jobscrawler.application.port.in.collect.CollectCommand;
import io.github.akolpako.jobscrawler.application.port.out.collect.SourceBlockedException;
import io.github.akolpako.jobscrawler.application.port.out.collect.SourceUnavailableException;
import io.github.akolpako.jobscrawler.domain.assertion.RunsAssert;
import io.github.akolpako.jobscrawler.domain.assertion.VacancyAssert;
import io.github.akolpako.jobscrawler.domain.evaluation.Band;
import io.github.akolpako.jobscrawler.domain.fixture.SourceConfigFixture;
import io.github.akolpako.jobscrawler.domain.fixture.VacancyFixture;
import io.github.akolpako.jobscrawler.domain.run.RunMark;
import io.github.akolpako.jobscrawler.domain.run.RunStatus;
import io.github.akolpako.jobscrawler.domain.vacancy.Vacancy;
import io.github.akolpako.jobscrawler.domain.vacancy.VacancyStatus;
import java.time.Duration;
import java.util.List;
import org.junit.jupiter.api.Test;

class CollectServiceClosedTest extends CollectHarness {

    private Vacancy waiting(VacancyStatus status) {
        return StoredVacancies.store(vacancies, VacancyFixture.create().decided(status));
    }

    private Vacancy rated() {
        return StoredVacancies.store(vacancies, VacancyFixture.create().rated(Band.GREEN, 1));
    }

    @Test
    void start_newVacancyTakenDown_closesIt() {
        Vacancy vacancy = rated();

        serviceAt(LATER).start(CollectCommand.ALL);

        VacancyAssert.assertThat(vacancies.get(vacancy)).hasStatus(VacancyStatus.CLOSED);
    }

    @Test
    void start_vacancyTakenDownOnOneOfTwoSites_staysOpen() {
        Vacancy vacancy = StoredVacancies.store(
                vacancies, VacancyFixture.create().rated(Band.GREEN, 1).alsoOn("linkedin", "4000000101"));

        List<String> runIds = serviceAt(LATER).start(CollectCommand.ALL);

        VacancyAssert.assertThat(vacancies.get(vacancy))
                .hasStatus(VacancyStatus.NEW)
                .hasTakenDownPostings("jobsch:" + vacancy.id());
        RunsAssert.assertThat(runsOf(runIds))
                .singleElement()
                .extracting(run -> run.counters().closed())
                .isEqualTo(0);
    }

    @Test
    void start_vacancyTakenDownOnOneSite_isNotAskedAgain() {
        Vacancy vacancy = StoredVacancies.store(
                vacancies, VacancyFixture.create().rated(Band.GREEN, 1).alsoOn("linkedin", "4000000101"));
        sourceConfigs.replace(SourceConfigFixture.create()
                .withId("jobsch")
                .withMinIntervalMinutes(0)
                .build());
        serviceAt(LATER).start(CollectCommand.ALL);

        serviceAt(LATER.plus(Duration.ofMinutes(1))).start(CollectCommand.ALL);

        SourceRequestsAssert.assertThat(jobsch).hasCheckedOpen(vacancy.id());
    }

    @Test
    void start_vacancyTakenDownOnTheLastSite_closesIt() {
        Vacancy vacancy = StoredVacancies.store(
                vacancies, VacancyFixture.create().rated(Band.GREEN, 1).alsoOn("linkedin", "4000000101"));
        vacancies.update(takenDownOnLinkedIn(vacancies.get(vacancy)));

        serviceAt(LATER).start(CollectCommand.ALL);

        VacancyAssert.assertThat(vacancies.get(vacancy)).hasStatus(VacancyStatus.CLOSED);
    }

    private static Vacancy takenDownOnLinkedIn(Vacancy vacancy) {
        vacancy.takePostingDown("linkedin", NOW);
        return vacancy;
    }

    @Test
    void start_primaryTakenDownWhileItsMergedPostingIsListed_staysOpen() {
        Vacancy primary = rated();
        StoredVacancies.store(
                vacancies, VacancyFixture.create().withSource("linkedin").merged(primary.id()));

        serviceAt(LATER).start(CollectCommand.ALL);

        VacancyAssert.assertThat(vacancies.get(primary))
                .hasStatus(VacancyStatus.NEW)
                .hasTakenDownPostings("jobsch:" + primary.id());
    }

    @Test
    void start_lastPostingOfTheGroupTakenDown_closesThePrimary() {
        Vacancy primary = StoredVacancies.store(
                vacancies, VacancyFixture.create().withSource("linkedin").rated(Band.GREEN, 1));
        vacancies.update(takenDownOnLinkedIn(vacancies.get(primary)));
        Vacancy merged =
                StoredVacancies.store(vacancies, VacancyFixture.create().merged(primary.id()));

        List<String> runIds = serviceAt(LATER).start(CollectCommand.ALL);

        VacancyAssert.assertThat(vacancies.get(primary)).hasStatus(VacancyStatus.CLOSED);
        VacancyAssert.assertThat(vacancies.get(merged))
                .isMergedInto(primary.id())
                .hasTakenDownPostings("jobsch:" + merged.id());
        RunsAssert.assertThat(runsOf(runIds))
                .singleElement()
                .extracting(run -> run.counters().closed())
                .isEqualTo(1);
    }

    @Test
    void start_mergedPostingOfAPrimaryTheUserIsDoneWith_isNotAsked() {
        Vacancy applied = StoredVacancies.store(
                vacancies, VacancyFixture.create().withSource("linkedin").decided(VacancyStatus.APPLIED));
        StoredVacancies.store(vacancies, VacancyFixture.create().merged(applied.id()));

        serviceAt(LATER).start(CollectCommand.ALL);

        SourceRequestsAssert.assertThat(jobsch).hasCheckedOpen();
    }

    @Test
    void start_vacancyTakenDown_countsClosed() {
        rated();

        List<String> runIds = serviceAt(LATER).start(CollectCommand.ALL);

        RunsAssert.assertThat(runsOf(runIds))
                .singleElement()
                .hasStatus(RunStatus.OK)
                .extracting(run -> run.counters().closed())
                .isEqualTo(1);
    }

    @Test
    void start_vacancyStillOpen_keepsIt() {
        Vacancy vacancy = rated();
        jobsch.withText(vacancy.sources().getFirst().externalId(), "Java.");

        serviceAt(LATER).start(CollectCommand.ALL);

        VacancyAssert.assertThat(vacancies.get(vacancy)).hasStatus(VacancyStatus.NEW);
    }

    @Test
    void start_vacancyMarkedInactive_closesIt() {
        Vacancy vacancy = rated();
        String externalId = vacancy.sources().getFirst().externalId();
        jobsch.withText(externalId, "Java.").withClosed(externalId);

        serviceAt(LATER).start(CollectCommand.ALL);

        VacancyAssert.assertThat(vacancies.get(vacancy)).hasStatus(VacancyStatus.CLOSED);
    }

    @Test
    void start_vacanciesUserMayStillActOn_areChecked() {
        List<Vacancy> checked = List.of(
                waiting(VacancyStatus.SHORTLISTED),
                waiting(VacancyStatus.PREPARING),
                waiting(VacancyStatus.PREPARED),
                rated());

        serviceAt(LATER).start(CollectCommand.ALL);

        assertThat(checked)
                .extracting(vacancy -> vacancies.get(vacancy).status())
                .containsOnly(VacancyStatus.CLOSED);
    }

    @Test
    void start_vacanciesUserIsDoneWith_areNotAsked() {
        waiting(VacancyStatus.APPLIED);
        waiting(VacancyStatus.REJECTED);
        StoredVacancies.store(vacancies, VacancyFixture.create().fetched());

        serviceAt(LATER).start(CollectCommand.ALL);

        SourceRequestsAssert.assertThat(jobsch).hasCheckedOpen();
    }

    @Test
    void start_moreToAskThanTextsPerRun_asksSeenLongestAgoUpToLimit() {
        sourceConfigs.replace(
                SourceConfigFixture.create().withId("jobsch").withTextsPerRun(2).build());
        rated();
        rated();
        rated();

        List<String> runIds = serviceAt(LATER).start(CollectCommand.ALL);

        SourceRequestsAssert.assertThat(jobsch).hasCheckedOpen("v1", "v2");
        RunsAssert.assertThat(runsOf(runIds)).singleElement().hasMarks(RunMark.LIMIT);
    }

    @Test
    void start_limitReachedLastRun_asksTheRestFirst() {
        sourceConfigs.replace(SourceConfigFixture.create()
                .withId("jobsch")
                .withTextsPerRun(1)
                .withMinIntervalMinutes(0)
                .build());
        String first = rated().sources().getFirst().externalId();
        String second = rated().sources().getFirst().externalId();
        jobsch.withText(first, "Java.").withText(second, "Java.");
        serviceAt(LATER).start(CollectCommand.ALL);

        serviceAt(LATER.plus(Duration.ofMinutes(1))).start(CollectCommand.ALL);

        SourceRequestsAssert.assertThat(jobsch).hasCheckedOpen("v1", "v2");
    }

    @Test
    void start_vacancyReturnedBySearch_isNotAsked() {
        Vacancy vacancy = rated();
        String externalId = vacancy.sources().getFirst().externalId();
        jobsch.withPages("java", List.of(card(externalId)));

        serviceAt(LATER).start(CollectCommand.ALL);

        SourceRequestsAssert.assertThat(jobsch).hasCheckedOpen();
    }

    @Test
    void start_vacancyOfOtherSource_isNotAsked() {
        rated();
        sourceConfigs.replace(
                SourceConfigFixture.create().withId("swissdevjobs").build());

        serviceAt(LATER).start(new CollectCommand("swissdevjobs", false));

        SourceRequestsAssert.assertThat(swissdevjobs).hasCheckedOpen();
    }

    @Test
    void start_dryRun_asksNothing() {
        rated();

        serviceAt(LATER).start(new CollectCommand(null, true));

        SourceRequestsAssert.assertThat(jobsch).hasCheckedOpen();
    }

    @Test
    void start_checkAfterTexts_comesLast() {
        rated();
        jobsch.withPages("java", List.of(card("b1"))).withText("b1", "Java.");

        serviceAt(LATER).start(CollectCommand.ALL);

        SourceRequestsAssert.assertThat(jobsch).hasRequests("search java 0", "text b1", "open v1");
    }

    @Test
    void start_siteUnavailable_recordsErrorAndStopsChecking() {
        Vacancy first = rated();
        Vacancy second = rated();
        String firstId = first.sources().getFirst().externalId();
        jobsch.failOn(
                "open " + firstId,
                new SourceUnavailableException("jobsch open: 503"),
                new SourceUnavailableException("jobsch open: 503"),
                new SourceUnavailableException("jobsch open: 503"));

        List<String> runIds = serviceAt(LATER).start(CollectCommand.ALL);

        RunsAssert.assertThat(runsOf(runIds))
                .singleElement()
                .hasStatus(RunStatus.OK)
                .hasErrors("jobsch open: 503");
        assertThat(List.of(first, second))
                .extracting(vacancy -> vacancies.get(vacancy).status())
                .containsOnly(VacancyStatus.NEW);
    }

    @Test
    void start_siteBlocks_marksBlocked() {
        Vacancy vacancy = rated();
        jobsch.failOn(
                "open " + vacancy.sources().getFirst().externalId(), new SourceBlockedException("jobsch open: 429"));

        List<String> runIds = serviceAt(LATER).start(CollectCommand.ALL);

        RunsAssert.assertThat(runsOf(runIds)).singleElement().hasMarks(RunMark.BLOCKED);
    }
}
