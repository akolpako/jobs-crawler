package io.github.akolpako.jobscrawler.application.collect;

import static org.assertj.core.api.Assertions.assertThat;

import io.github.akolpako.jobscrawler.application.fake.SourceRequestsAssert;
import io.github.akolpako.jobscrawler.application.port.in.collect.CollectCommand;
import io.github.akolpako.jobscrawler.domain.assertion.RunsAssert;
import io.github.akolpako.jobscrawler.domain.assertion.VacancyAssert;
import io.github.akolpako.jobscrawler.domain.company.Company;
import io.github.akolpako.jobscrawler.domain.config.TitleRules;
import io.github.akolpako.jobscrawler.domain.evaluation.CriteriaVersion;
import io.github.akolpako.jobscrawler.domain.evaluation.RuleBreach;
import io.github.akolpako.jobscrawler.domain.fixture.ApplicationFixture;
import io.github.akolpako.jobscrawler.domain.fixture.CompanyFixture;
import io.github.akolpako.jobscrawler.domain.fixture.CriteriaFixture;
import io.github.akolpako.jobscrawler.domain.fixture.RunFixture;
import io.github.akolpako.jobscrawler.domain.fixture.SettingsFixture;
import io.github.akolpako.jobscrawler.domain.fixture.SourceConfigFixture;
import io.github.akolpako.jobscrawler.domain.fixture.VacancyCardFixture;
import io.github.akolpako.jobscrawler.domain.place.CityPlaces;
import io.github.akolpako.jobscrawler.domain.run.RunCounters;
import io.github.akolpako.jobscrawler.domain.run.RunMark;
import io.github.akolpako.jobscrawler.domain.run.RunStage;
import io.github.akolpako.jobscrawler.domain.shared.Actor;
import io.github.akolpako.jobscrawler.domain.vacancy.Attrs;
import io.github.akolpako.jobscrawler.domain.vacancy.CardAdvice;
import io.github.akolpako.jobscrawler.domain.vacancy.SourceRef;
import io.github.akolpako.jobscrawler.domain.vacancy.Vacancy;
import io.github.akolpako.jobscrawler.domain.vacancy.VacancySnapshot;
import io.github.akolpako.jobscrawler.domain.vacancy.VacancyState;
import io.github.akolpako.jobscrawler.domain.vacancy.VacancyStatus;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

class CollectServiceCardsTest extends CollectHarness {

    private static final String LOGO = "https://media.jobs.ch/images/logo-1";

    @Nested
    class CardMarks {

        private static final CriteriaVersion JUDGED_WITH =
                CriteriaFixture.create().firstVersion(NOW);

        @BeforeEach
        void saveTheCriteria() {
            criteria.insert(JUDGED_WITH);
        }

        private Vacancy waiting(String externalId, int dayOfNovember) {
            jobsch.withText(externalId, "Java and Spring " + externalId + ".");
            return vacancies.insert(Vacancy.discover(
                    VacancyCardFixture.create()
                            .withExternalId(externalId)
                            .withPostedAt(LocalDate.of(2026, 11, dayOfNovember))
                            .build(),
                    VacancyCardFixture.RULES,
                    null,
                    NOW));
        }

        private void judged(String externalId, int dayOfNovember, CardAdvice advice) {
            Vacancy vacancy = waiting(externalId, dayOfNovember);
            vacancy.judgeCard(advice, JUDGED_WITH.version(), NOW);
            vacancies.update(vacancy);
        }

        private void returnedByUser(String externalId, int dayOfNovember) {
            Vacancy vacancy = waiting(externalId, dayOfNovember);
            vacancy.rejectByCard(
                    List.of(new RuleBreach("role", vacancy.role(), "Role")), JUDGED_WITH, CityPlaces.UNRECOGNISED, NOW);
            vacancy.returnToEvaluation(Actor.USER, NOW);
            vacancies.update(vacancy);
        }

        @Test
        void start_putOffByCard_fetchesItAfterTheOthers() {
            judged("a1", 13, CardAdvice.LATER);
            waiting("a2", 10);
            judged("a3", 11, CardAdvice.DOWNLOAD);
            returnedByUser("a4", 12);

            service().start(CollectCommand.ALL);

            SourceRequestsAssert.assertThat(jobsch).hasFetchedTexts("a4", "a3", "a2", "a1");
        }

        @Test
        void start_putOffUnderOtherFilterRules_fetchesItInItsPlace() {
            judged("a1", 13, CardAdvice.LATER);
            waiting("a2", 10);
            criteria.insert(JUDGED_WITH.next(
                    CriteriaFixture.create().withNotes("No agencies").build(), NOW));

            service().start(CollectCommand.ALL);

            SourceRequestsAssert.assertThat(jobsch).hasFetchedTexts("a1", "a2");
        }

        @Test
        void start_putOffUnderOtherPointRules_staysLast() {
            judged("a1", 13, CardAdvice.LATER);
            waiting("a2", 10);
            criteria.insert(JUDGED_WITH.next(
                    CriteriaFixture.create().withPlusWeight(1, 3).build(), NOW));

            service().start(CollectCommand.ALL);

            SourceRequestsAssert.assertThat(jobsch).hasFetchedTexts("a2", "a1");
        }
    }

    @Nested
    class Cards {

        @Test
        void start_newCards_storesEveryCard() {
            twoEngineersAndAJunior();

            service().start(CollectCommand.ALL);

            assertThat(vacancies.findKnownExternalIds("jobsch", List.of("a1", "a2", "a3")))
                    .containsExactlyInAnyOrder("a1", "a2", "a3");
        }

        @Test
        void start_titleFails_storesTitleRejected() {
            twoEngineersAndAJunior();

            service().start(CollectCommand.ALL);

            assertThat(vacancies.findByStatus(VacancyStatus.TITLE_REJECTED))
                    .extracting(Vacancy::role)
                    .containsExactly("Junior Engineer");
        }

        @Test
        void start_newCards_countsThem() {
            twoEngineersAndAJunior();

            List<String> runIds = service().start(CollectCommand.ALL);

            RunsAssert.assertThat(runsOf(runIds))
                    .singleElement()
                    .hasCounters(new RunCounters(3, 3, 1, 3, 2, 4, 0, 0, 0, 0, null));
        }

        @Test
        void start_newCards_endsRunOk() {
            twoEngineersAndAJunior();

            List<String> runIds = service().start(CollectCommand.ALL);

            RunsAssert.assertThat(runsOf(runIds))
                    .singleElement()
                    .hasStage(RunStage.COLLECT)
                    .isOk()
                    .hasFinishedAt(NOW);
        }

        @Test
        void start_cardsSeenBefore_storesNothingNew() {
            twoEngineersAndAJunior();
            service().start(CollectCommand.ALL);

            List<String> runIds = serviceAt(LATER).start(CollectCommand.ALL);

            RunsAssert.assertThat(runsOf(runIds))
                    .singleElement()
                    .hasCounters(new RunCounters(3, 0, 0, 0, 0, 2, 0, 0, 0, 0, null));
        }

        @Test
        void start_cardSeenBefore_updatesLastSeenAt() {
            jobsch.withPages("java", List.of(card("a1"))).withText("a1", "Java and Spring.");
            service().start(CollectCommand.ALL);

            serviceAt(LATER).start(CollectCommand.ALL);

            assertThat(vacancies.findByStatus(VacancyStatus.FETCHED))
                    .singleElement(VacancyAssert.VACANCY)
                    .firstSource()
                    .wasLastSeenAt(LATER);
        }

        @Test
        void start_cardSeenBeforeShowsALogo_givesItsPostingTheLogo() {
            jobsch.withPages("java", List.of(card("a1"))).withText("a1", "Java and Spring.");
            service().start(CollectCommand.ALL);
            jobsch.withPages(
                    "java",
                    List.of(VacancyCardFixture.create()
                            .withExternalId("a1")
                            .withLogoUrl(LOGO)
                            .build()));

            serviceAt(LATER).start(CollectCommand.ALL);

            assertThat(vacancies.findByStatus(VacancyStatus.FETCHED))
                    .singleElement(VacancyAssert.VACANCY)
                    .firstSource()
                    .hasLogo(LOGO);
        }

        @Test
        void start_cardSeenBeforeWithoutTheCityEnding_shortensTheStoredTitle() {
            jobsch.withPages(
                            "java",
                            List.of(VacancyCardFixture.create()
                                    .withExternalId("a1")
                                    .withRole("Software Engineer - Bern")
                                    .build()))
                    .withText("a1", "Java and Spring.");
            service().start(CollectCommand.ALL);
            jobsch.withPages(
                    "java",
                    List.of(VacancyCardFixture.create()
                            .withExternalId("a1")
                            .withRole("Software Engineer")
                            .build()));

            serviceAt(LATER).start(CollectCommand.ALL);

            assertThat(vacancies.findByStatus(VacancyStatus.FETCHED))
                    .singleElement()
                    .extracting(Vacancy::role)
                    .isEqualTo("Software Engineer");
        }

        @Test
        void start_newCardWithLogo_storesItWithThePosting() {
            jobsch.withPages(
                            "java",
                            List.of(VacancyCardFixture.create()
                                    .withExternalId("a1")
                                    .withLogoUrl(LOGO)
                                    .build()))
                    .withText("a1", "Java and Spring.");

            service().start(CollectCommand.ALL);

            assertThat(vacancies.findByStatus(VacancyStatus.FETCHED))
                    .singleElement(VacancyAssert.VACANCY)
                    .firstSource()
                    .hasLogo(LOGO);
        }

        @Test
        void start_sameCardInTwoQueries_storesItOnce() {
            sourceConfigs.replace(SourceConfigFixture.create()
                    .withId("jobsch")
                    .withKeywords("java", "spring")
                    .build());
            jobsch.withPages("java", List.of(card("a1")))
                    .withPages("spring", List.of(card("a1")))
                    .withText("a1", "Java and Spring.");

            List<String> runIds = service().start(CollectCommand.ALL);

            RunsAssert.assertThat(runsOf(runIds))
                    .singleElement()
                    .hasCounters(new RunCounters(2, 1, 0, 1, 1, 3, 0, 0, 0, 0, null));
        }

        @Test
        void start_lastPage_stopsSearching() {
            twoEngineersAndAJunior();

            service().start(CollectCommand.ALL);

            SourceRequestsAssert.assertThat(jobsch).hasSearched("java 0", "java 1");
        }

        @Test
        void start_pageBudgetReached_stopsSearching() {
            sourceConfigs.replace(SourceConfigFixture.create()
                    .withId("jobsch")
                    .withPagesPerQuery(2)
                    .build());
            jobsch.withPages("java", List.of(card("a1")), List.of(card("a2")), List.of(card("a3")));

            service().start(CollectCommand.ALL);

            SourceRequestsAssert.assertThat(jobsch).hasSearched("java 0", "java 1");
        }

        @Test
        void start_pageBudgetReached_marksPageCap() {
            sourceConfigs.replace(SourceConfigFixture.create()
                    .withId("jobsch")
                    .withPagesPerQuery(2)
                    .build());
            jobsch.withPages("java", List.of(card("a1")), List.of(card("a2")), List.of(card("a3")));

            List<String> runIds = service().start(CollectCommand.ALL);

            RunsAssert.assertThat(runsOf(runIds)).singleElement().hasMarks(RunMark.PAGE_CAP);
        }

        @Test
        void start_pageBudgetEndsOnLastPage_marksNothing() {
            sourceConfigs.replace(SourceConfigFixture.create()
                    .withId("jobsch")
                    .withPagesPerQuery(2)
                    .build());
            jobsch.withPages("java", List.of(card("a1")), List.of(card("a2")));

            List<String> runIds = service().start(CollectCommand.ALL);

            RunsAssert.assertThat(runsOf(runIds)).singleElement().hasMarks();
        }
    }

    @Nested
    class SearchPeriods {

        private static final Instant DAY_AND_A_HALF_AGO = NOW.minus(Duration.ofHours(36));

        @Test
        void start_noCompleteSearchBefore_looksBackAWeek() {
            twoEngineersAndAJunior();

            service().start(CollectCommand.ALL);

            SourceRequestsAssert.assertThat(jobsch).hasSearchPeriods(Duration.ofDays(7), Duration.ofDays(7));
        }

        @Test
        void start_completeSearchBefore_looksBackToItsStart() {
            runs.insert(RunFixture.collect()
                    .startedAt(DAY_AND_A_HALF_AGO)
                    .succeededAt(DAY_AND_A_HALF_AGO.plusSeconds(60))
                    .build());
            jobsch.withPages("java", List.of(card("a1")));

            service().start(CollectCommand.ALL);

            SourceRequestsAssert.assertThat(jobsch).hasSearchPeriods(Duration.ofHours(36));
        }

        @Test
        void start_emptyAnswerAfterTheSearch_looksBackToTheSearchWithCards() {
            runs.insert(RunFixture.collect()
                    .withFound(3)
                    .startedAt(DAY_AND_A_HALF_AGO)
                    .succeededAt(DAY_AND_A_HALF_AGO.plusSeconds(60))
                    .build());
            runs.insert(RunFixture.collect()
                    .withMarks(RunMark.EMPTY)
                    .startedAt(NOW.minus(Duration.ofHours(12)))
                    .succeededAt(NOW.minus(Duration.ofHours(12)).plusSeconds(60))
                    .build());
            jobsch.withPages("java", List.of(card("a1")));

            service().start(CollectCommand.ALL);

            SourceRequestsAssert.assertThat(jobsch).hasSearchPeriods(Duration.ofHours(36));
        }

        @Test
        void start_onlyBlockedSearchBefore_looksBackAWeek() {
            runs.insert(RunFixture.collect()
                    .withMarks(RunMark.BLOCKED)
                    .startedAt(DAY_AND_A_HALF_AGO)
                    .succeededAt(DAY_AND_A_HALF_AGO.plusSeconds(60))
                    .build());
            jobsch.withPages("java", List.of(card("a1")));

            service().start(CollectCommand.ALL);

            SourceRequestsAssert.assertThat(jobsch).hasSearchPeriods(Duration.ofDays(7));
        }
    }

    @Nested
    class EmptyAnswers {

        private static final Instant THREE_DAYS_AGO = NOW.minus(Duration.ofDays(3));
        private static final Instant TWO_DAYS_AGO = NOW.minus(Duration.ofDays(2));
        private static final Instant YESTERDAY = NOW.minus(Duration.ofDays(1));

        @Test
        void start_noCardWhereTheLastTwoSearchesFoundSome_marksEmpty() {
            searchedWithCards(THREE_DAYS_AGO);
            searchedWithCards(TWO_DAYS_AGO);

            List<String> runIds = service().start(CollectCommand.ALL);

            RunsAssert.assertThat(runsOf(runIds)).singleElement().isOk().hasMarks(RunMark.EMPTY);
        }

        @Test
        void start_noCardAfterOneSearchWithCards_marksNothing() {
            searchedWithCards(TWO_DAYS_AGO);

            List<String> runIds = service().start(CollectCommand.ALL);

            RunsAssert.assertThat(runsOf(runIds)).singleElement().isOk().hasMarks();
        }

        @Test
        void start_noCardWhereTheLastSearchFoundNone_marksNothing() {
            searchedWithCards(THREE_DAYS_AGO);
            runs.insert(RunFixture.collect()
                    .withFound(0)
                    .startedAt(TWO_DAYS_AGO)
                    .succeededAt(TWO_DAYS_AGO.plusSeconds(60))
                    .build());

            List<String> runIds = service().start(CollectCommand.ALL);

            RunsAssert.assertThat(runsOf(runIds)).singleElement().hasMarks();
        }

        @Test
        void start_noCardAgainAfterAnEmptyAnswer_marksEmptyAgain() {
            searchedWithCards(THREE_DAYS_AGO);
            searchedWithCards(TWO_DAYS_AGO);
            runs.insert(RunFixture.collect()
                    .withMarks(RunMark.EMPTY)
                    .startedAt(YESTERDAY)
                    .succeededAt(YESTERDAY.plusSeconds(60))
                    .build());

            List<String> runIds = service().start(CollectCommand.ALL);

            RunsAssert.assertThat(runsOf(runIds)).singleElement().hasMarks(RunMark.EMPTY);
        }

        @Test
        void start_cardsWhereTheLastTwoSearchesFoundSome_marksNothing() {
            searchedWithCards(THREE_DAYS_AGO);
            searchedWithCards(TWO_DAYS_AGO);
            jobsch.withPages("java", List.of(card("a1")));

            List<String> runIds = service().start(CollectCommand.ALL);

            RunsAssert.assertThat(runsOf(runIds)).singleElement().hasMarks();
        }

        @Test
        void start_dryRunWithoutCard_marksEmpty() {
            searchedWithCards(THREE_DAYS_AGO);
            searchedWithCards(TWO_DAYS_AGO);

            List<String> runIds = service().start(DRY_RUN);

            RunsAssert.assertThat(runsOf(runIds)).singleElement().hasMarks(RunMark.EMPTY);
        }

        private void searchedWithCards(Instant at) {
            runs.insert(RunFixture.collect()
                    .withFound(5)
                    .startedAt(at)
                    .succeededAt(at.plusSeconds(60))
                    .build());
        }
    }

    @Nested
    class Texts {

        @Test
        void start_discovered_fetchesTexts() {
            twoEngineersAndAJunior();

            service().start(CollectCommand.ALL);

            assertThat(vacancies.findByStatus(VacancyStatus.FETCHED))
                    .extracting(Vacancy::text)
                    .containsExactlyInAnyOrder("Java and Spring.", "Kotlin and Java.");
        }

        @Test
        void start_textWithFacts_fillsEmptyFactsOfVacancy() {
            jobsch.withPages(
                            "java",
                            List.of(VacancyCardFixture.create()
                                    .withExternalId("a1")
                                    .withAttrs(new Attrs(null, null, null, "German", null, null))
                                    .build()))
                    .withText("a1", "Java and Spring.", new Attrs(null, null, null, "English", null, "Full-time"));

            service().start(CollectCommand.ALL);

            assertThat(vacancies.findByStatus(VacancyStatus.FETCHED))
                    .singleElement()
                    .extracting(Vacancy::attrs)
                    .isEqualTo(new Attrs(null, null, null, "German", null, "Full-time"));
        }

        @Test
        void start_textWithLogo_givesThePostingTheLogo() {
            jobsch.withPages("java", List.of(card("a1"))).withTextAndLogo("a1", "Java and Spring.", LOGO);

            service().start(CollectCommand.ALL);

            assertThat(vacancies.findByStatus(VacancyStatus.FETCHED))
                    .singleElement(VacancyAssert.VACANCY)
                    .firstSource()
                    .hasLogo(LOGO);
        }

        @Test
        void start_discovered_fetchesFreshestFirst() {
            jobsch.withPages(
                    "java",
                    List.of(
                            VacancyCardFixture.create()
                                    .withExternalId("a1")
                                    .withPostedAt(LocalDate.of(2026, 11, 10))
                                    .build(),
                            VacancyCardFixture.create()
                                    .withExternalId("a2")
                                    .withPostedAt(LocalDate.of(2026, 11, 13))
                                    .build(),
                            VacancyCardFixture.create()
                                    .withExternalId("a3")
                                    .withPostedAt(LocalDate.of(2026, 11, 12))
                                    .build()));

            service().start(CollectCommand.ALL);

            SourceRequestsAssert.assertThat(jobsch).hasFetchedTexts("a2", "a3", "a1");
        }

        @Test
        void start_moreDiscoveredThanBudget_marksLimit() {
            sourceConfigs.replace(SourceConfigFixture.create()
                    .withId("jobsch")
                    .withTextsPerRun(1)
                    .build());
            twoEngineersAndAJunior();

            List<String> runIds = service().start(CollectCommand.ALL);

            RunsAssert.assertThat(runsOf(runIds)).singleElement().hasMarks(RunMark.LIMIT);
        }

        @Test
        void start_moreDiscoveredThanBudget_leavesRestDiscovered() {
            sourceConfigs.replace(SourceConfigFixture.create()
                    .withId("jobsch")
                    .withTextsPerRun(1)
                    .build());
            twoEngineersAndAJunior();

            service().start(CollectCommand.ALL);

            assertThat(vacancies.findByStatus(VacancyStatus.DISCOVERED)).hasSize(1);
        }

        @Test
        void start_restLeftByLimit_isFetchedByNextRun() {
            sourceConfigs.replace(SourceConfigFixture.create()
                    .withId("jobsch")
                    .withTextsPerRun(1)
                    .build());
            twoEngineersAndAJunior();
            service().start(CollectCommand.ALL);

            List<String> runIds = serviceAt(LATER).start(CollectCommand.ALL);

            RunsAssert.assertThat(runsOf(runIds))
                    .singleElement()
                    .extracting(run -> run.counters().fetched())
                    .isEqualTo(1);
            assertThat(vacancies.findByStatus(VacancyStatus.DISCOVERED)).isEmpty();
        }

        @Test
        void start_textGone_closesVacancy() {
            jobsch.withPages("java", List.of(card("a1"), card("a2"))).withText("a2", "Kotlin and Java.");

            service().start(CollectCommand.ALL);

            assertThat(vacancies.findByStatus(VacancyStatus.CLOSED))
                    .extracting(Vacancy::role)
                    .containsExactly("Senior Software Engineer");
        }

        @Test
        void start_textGone_countsClosedWithoutError() {
            jobsch.withPages("java", List.of(card("a1"), card("a2"))).withText("a2", "Kotlin and Java.");

            List<String> runIds = service().start(CollectCommand.ALL);

            RunsAssert.assertThat(runsOf(runIds))
                    .singleElement()
                    .isOk()
                    .extracting(run -> run.counters().closed())
                    .isEqualTo(1);
        }

        @Test
        void start_textGoneInEarlierRun_isNotRequestedAgain() {
            jobsch.withPages("java", List.of(card("a1"))).withText("a2", "Kotlin and Java.");
            service().start(CollectCommand.ALL);

            serviceAt(LATER).start(CollectCommand.ALL);

            SourceRequestsAssert.assertThat(jobsch).hasFetchedTexts("a1");
        }

        @Test
        void start_textOfInactiveVacancy_closesIt() {
            jobsch.withPages("java", List.of(card("a1")))
                    .withText("a1", "Java.")
                    .withClosed("a1");

            service().start(CollectCommand.ALL);

            assertThat(vacancies.findByStatus(VacancyStatus.CLOSED)).hasSize(1);
        }

        @Test
        void start_textGone_fetchesOthers() {
            jobsch.withPages("java", List.of(card("a1"), card("a2"))).withText("a2", "Kotlin and Java.");

            service().start(CollectCommand.ALL);

            assertThat(vacancies.findByStatus(VacancyStatus.FETCHED))
                    .extracting(Vacancy::text)
                    .containsExactly("Kotlin and Java.");
        }

        @Test
        void start_titleRejectedPassesChangedRules_fetchesItsText() {
            vacancies.insert(Vacancy.discover(
                    VacancyCardFixture.create()
                            .withExternalId("a1")
                            .withRole("Java Developer")
                            .build(),
                    RULES,
                    null,
                    NOW));
            settings.replace(SettingsFixture.create()
                    .withTitleRules(new TitleRules(List.of("developer"), List.of(), List.of()))
                    .build());
            jobsch.withText("a1", "Java and Spring.");

            serviceAt(LATER).start(CollectCommand.ALL);

            assertThat(vacancies.findByStatus(VacancyStatus.FETCHED))
                    .extracting(Vacancy::role)
                    .containsExactly("Java Developer");
        }
    }

    @Nested
    class TitleMatch {

        @Test
        void start_titleFails_storesFailWord() {
            twoEngineersAndAJunior();

            service().start(CollectCommand.ALL);

            assertThat(vacancies.findByStatus(VacancyStatus.TITLE_REJECTED))
                    .singleElement(VacancyAssert.VACANCY)
                    .isTitleRejectedFor("junior");
        }

        @Test
        void start_storedWithoutWord_getsWordFromCurrentRules() {
            Vacancy old = vacancies.insert(Vacancy.discover(
                    VacancyCardFixture.create()
                            .withExternalId("a1")
                            .withRole("Junior Engineer")
                            .build(),
                    RULES,
                    null,
                    NOW));
            vacancies.update(Vacancy.restore(new VacancySnapshot(
                    old.id(),
                    null,
                    null,
                    old.role(),
                    null,
                    old.sources(),
                    null,
                    old.attrs(),
                    new VacancyState.TitleRejected(null),
                    old.evaluation(),
                    old.history(),
                    List.of(),
                    null,
                    null,
                    null,
                    null,
                    List.of(),
                    false,
                    old.version())));

            serviceAt(LATER).start(CollectCommand.ALL);

            assertThat(vacancies.findById(old.id())).get(VacancyAssert.VACANCY).isTitleRejectedFor("junior");
        }

        @Test
        void start_sameWord_leavesVacancyUntouched() {
            Vacancy stored = vacancies.insert(Vacancy.discover(
                    VacancyCardFixture.create()
                            .withExternalId("a1")
                            .withRole("Junior Engineer")
                            .build(),
                    RULES,
                    null,
                    NOW));

            serviceAt(LATER).start(CollectCommand.ALL);

            assertThat(vacancies.findById(stored.id()))
                    .get(VacancyAssert.VACANCY)
                    .hasVersion(0L);
        }
    }

    @Nested
    class Companies {

        private Vacancy stored(String source, String externalId) {
            return vacancies.findByStatus(VacancyStatus.FETCHED).stream()
                    .filter(vacancy -> vacancy.sources().getFirst().externalId().equals(externalId))
                    .filter(vacancy -> vacancy.sources().getFirst().source().equals(source))
                    .findFirst()
                    .orElseThrow();
        }

        @Test
        void start_newCompany_createsIt() {
            jobsch.withPages(
                            "java",
                            List.of(VacancyCardFixture.create()
                                    .withExternalId("a1")
                                    .withCompany("Example AG")
                                    .build()))
                    .withText("a1", "Java and Spring.");

            service().start(CollectCommand.ALL);

            assertThat(companies.findAll()).extracting(Company::name).containsExactly("Example AG");
        }

        @Test
        void start_newCompany_linksVacancyToIt() {
            jobsch.withPages(
                            "java",
                            List.of(VacancyCardFixture.create()
                                    .withExternalId("a1")
                                    .withCompany("Example AG")
                                    .build()))
                    .withText("a1", "Java and Spring.");

            service().start(CollectCommand.ALL);

            assertThat(stored("jobsch", "a1").companyId())
                    .isEqualTo(companies.findAll().getFirst().id());
        }

        @Test
        void start_companyKnownByAliasWithSuffix_linksExistingCompany() {
            Company post = companies.insert(CompanyFixture.create()
                    .unsaved()
                    .withName("Example Post")
                    .withAliases("Muster Post")
                    .build());
            jobsch.withPages(
                            "java",
                            List.of(VacancyCardFixture.create()
                                    .withExternalId("a1")
                                    .withCompany("Muster Post AG")
                                    .build()))
                    .withText("a1", "Java and Spring.");

            service().start(CollectCommand.ALL);

            assertThat(stored("jobsch", "a1").companyId()).isEqualTo(post.id());
            assertThat(companies.findAll()).hasSize(1);
        }

        @Test
        void start_twoSourcesMeetSameNewCompany_createItOnce() {
            sourceConfigs.replace(
                    SourceConfigFixture.create().withId("swissdevjobs").build());
            jobsch.withPages(
                            "java",
                            List.of(VacancyCardFixture.create()
                                    .withExternalId("a1")
                                    .withCompany("Example AG")
                                    .build()))
                    .withText("a1", "Java and Spring.");
            swissdevjobs
                    .withPages(
                            "java",
                            List.of(VacancyCardFixture.create()
                                    .withSource("swissdevjobs")
                                    .withExternalId("s1")
                                    .withCompany("EXAMPLE AG")
                                    .build()))
                    .withText("s1", "Java and Spring.");

            service().start(CollectCommand.ALL);

            assertThat(companies.findAll()).hasSize(1);
        }

        @Test
        void start_blockedCompany_storesFilteredOut() {
            companies.insert(CompanyFixture.create()
                    .unsaved()
                    .withName("Example AG")
                    .withBlocked("Consulting")
                    .build());
            jobsch.withPages(
                            "java",
                            List.of(VacancyCardFixture.create()
                                    .withExternalId("a1")
                                    .withCompany("Example AG")
                                    .build()))
                    .withText("a1", "Java and Spring.");

            service().start(CollectCommand.ALL);

            assertThat(vacancies.findByStatus(VacancyStatus.FILTERED))
                    .singleElement(VacancyAssert.VACANCY)
                    .isCompanyBlocked();
        }

        @Test
        void start_blockedCompany_downloadsNoText() {
            companies.insert(CompanyFixture.create()
                    .unsaved()
                    .withName("Example AG")
                    .withBlocked("Consulting")
                    .build());
            jobsch.withPages(
                            "java",
                            List.of(VacancyCardFixture.create()
                                    .withExternalId("a1")
                                    .withCompany("Example AG")
                                    .build()))
                    .withText("a1", "Java and Spring.");

            service().start(CollectCommand.ALL);

            SourceRequestsAssert.assertThat(jobsch).hasFetchedTexts();
        }

        @Test
        void start_watchedCompany_storesVacancyOffWatchListUntilRated() {
            companies.insert(CompanyFixture.create()
                    .unsaved()
                    .withName("Example AG")
                    .withWatch()
                    .build());
            jobsch.withPages(
                            "java",
                            List.of(VacancyCardFixture.create()
                                    .withExternalId("a1")
                                    .withCompany("Example AG")
                                    .build()))
                    .withText("a1", "Java and Spring.");

            service().start(CollectCommand.ALL);

            assertThat(vacancies.findByStatus(VacancyStatus.FETCHED))
                    .singleElement(VacancyAssert.VACANCY)
                    .isNotWatched();
        }

        @Test
        void start_blockedCompanyTitleFails_staysTitleRejected() {
            companies.insert(CompanyFixture.create()
                    .unsaved()
                    .withName("Example AG")
                    .withBlocked("Consulting")
                    .build());
            jobsch.withPages(
                    "java",
                    List.of(VacancyCardFixture.create()
                            .withExternalId("a1")
                            .withRole("Junior Engineer")
                            .withCompany("Example AG")
                            .build()));

            service().start(CollectCommand.ALL);

            assertThat(vacancies.findByStatus(VacancyStatus.TITLE_REJECTED)).hasSize(1);
        }

        @Test
        void start_cardOfApplication_isNotStored() {
            applications.insert(
                    ApplicationFixture.create().withLink(VacancyCardFixture.URL).build());
            jobsch.withPages(
                    "java",
                    List.of(VacancyCardFixture.create()
                            .withExternalId("a1")
                            .withCompany("Example AG")
                            .build()));

            List<String> runIds = service().start(CollectCommand.ALL);

            RunsAssert.assertThat(runsOf(runIds))
                    .singleElement()
                    .hasCounters(new RunCounters(1, 0, 0, 0, 0, 1, 0, 0, 0, 0, null));
        }

        @Test
        void start_dryRun_createsNoCompany() {
            jobsch.withPages(
                    "java",
                    List.of(VacancyCardFixture.create()
                            .withExternalId("a1")
                            .withCompany("Example AG")
                            .build()));

            service().start(new CollectCommand(null, true));

            assertThat(companies.findAll()).isEmpty();
        }
    }

    @Test
    void start_cardFromSearch_storesSourceReference() {
        jobsch.withPages("java", List.of(card("a1"))).withText("a1", "Java.");

        service().start(CollectCommand.ALL);

        assertThat(vacancies.findByStatus(VacancyStatus.FETCHED))
                .singleElement(VacancyAssert.VACANCY)
                .firstSource()
                .isEqualTo(new SourceRef("jobsch", "a1", VacancyCardFixture.URL, LocalDate.of(2026, 11, 13), NOW));
    }
}
