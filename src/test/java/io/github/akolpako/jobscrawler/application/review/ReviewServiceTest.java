package io.github.akolpako.jobscrawler.application.review;

import static io.github.akolpako.jobscrawler.application.fake.StoredVacancies.store;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.tuple;

import io.github.akolpako.jobscrawler.application.fake.FakeApplicationRepository;
import io.github.akolpako.jobscrawler.application.fake.FakeCompanyRepository;
import io.github.akolpako.jobscrawler.application.fake.FakeCriteriaRepository;
import io.github.akolpako.jobscrawler.application.fake.FakeRunRepository;
import io.github.akolpako.jobscrawler.application.fake.FakeSettingsRepository;
import io.github.akolpako.jobscrawler.application.fake.FakeSourceConfigRepository;
import io.github.akolpako.jobscrawler.application.fake.FakeVacancyRepository;
import io.github.akolpako.jobscrawler.application.fake.MutableClock;
import io.github.akolpako.jobscrawler.application.port.in.review.Review;
import io.github.akolpako.jobscrawler.application.port.in.review.Review.ReviewFlag;
import io.github.akolpako.jobscrawler.application.port.in.review.Review.ReviewList;
import io.github.akolpako.jobscrawler.application.port.in.review.Review.ReviewRow;
import io.github.akolpako.jobscrawler.application.port.in.vacancy.Decision;
import io.github.akolpako.jobscrawler.application.shared.PipelineClock;
import io.github.akolpako.jobscrawler.application.tracker.ApplicationTally;
import io.github.akolpako.jobscrawler.application.vacancy.DecisionService;
import io.github.akolpako.jobscrawler.domain.company.Company;
import io.github.akolpako.jobscrawler.domain.evaluation.Band;
import io.github.akolpako.jobscrawler.domain.evaluation.Criteria.HardRule;
import io.github.akolpako.jobscrawler.domain.evaluation.Criteria.Mark;
import io.github.akolpako.jobscrawler.domain.evaluation.Criteria.Rule;
import io.github.akolpako.jobscrawler.domain.evaluation.CriteriaVersion;
import io.github.akolpako.jobscrawler.domain.evaluation.Rating;
import io.github.akolpako.jobscrawler.domain.evaluation.Score;
import io.github.akolpako.jobscrawler.domain.fixture.ApplicationFixture;
import io.github.akolpako.jobscrawler.domain.fixture.CompanyFixture;
import io.github.akolpako.jobscrawler.domain.fixture.CriteriaFixture;
import io.github.akolpako.jobscrawler.domain.fixture.RunFixture;
import io.github.akolpako.jobscrawler.domain.fixture.SettingsFixture;
import io.github.akolpako.jobscrawler.domain.fixture.SourceConfigFixture;
import io.github.akolpako.jobscrawler.domain.fixture.VacancyFixture;
import io.github.akolpako.jobscrawler.domain.run.Run;
import io.github.akolpako.jobscrawler.domain.shared.Actor;
import io.github.akolpako.jobscrawler.domain.vacancy.DuplicateLink;
import io.github.akolpako.jobscrawler.domain.vacancy.Vacancy;
import io.github.akolpako.jobscrawler.domain.vacancy.VacancyStatus;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.List;
import java.util.Objects;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

class ReviewServiceTest {

    private static final Instant NOW = Instant.parse("2026-11-15T08:00:00Z");
    private static final Instant CREATED_AT = Instant.parse("2026-11-01T08:00:00Z");

    private final FakeVacancyRepository vacancies = new FakeVacancyRepository();
    private final FakeCompanyRepository companies = new FakeCompanyRepository();
    private final FakeCriteriaRepository criteria = new FakeCriteriaRepository();
    private final FakeSourceConfigRepository sources = new FakeSourceConfigRepository();
    private final FakeRunRepository runs = new FakeRunRepository();
    private final FakeApplicationRepository applications = new FakeApplicationRepository();
    private final FakeSettingsRepository settings = new FakeSettingsRepository();
    private final MutableClock clock = new MutableClock(NOW);
    private final PipelineClock pipelineClock = new PipelineClock(settings, clock);
    private final ReviewService service = new ReviewService(
            new ReviewLists(vacancies, companies, criteria, settings, pipelineClock),
            new ApplicationTally(applications, pipelineClock),
            criteria,
            sources,
            runs);

    private Company watchedCompany() {
        return companies.insert(CompanyFixture.create()
                .unsaved()
                .withName("Watched AG")
                .withWatch()
                .build());
    }

    private void activeCriteria(int version, CriteriaFixture fixture) {
        criteria.insert(new CriteriaVersion(version, CREATED_AT, fixture.build()));
    }

    private static List<String> keys(Review review) {
        return review.lists().stream().map(ReviewList::key).toList();
    }

    private static ReviewList list(Review review, String key) {
        return review.lists().stream()
                .filter(list -> list.key().equals(key))
                .findFirst()
                .orElseThrow();
    }

    private static List<String> roles(ReviewList list) {
        return list.rows().stream().map(row -> row.vacancy().role()).toList();
    }

    @Test
    void review_noVacancies_listsBandsThenWatch() {
        activeCriteria(1, CriteriaFixture.create());

        Review review = service.review();

        assertThat(review.lists())
                .extracting(ReviewList::key, ReviewList::name, ReviewList::rule)
                .containsExactly(
                        tuple("green", "Green", "Score 80 to 100"),
                        tuple("yellow", "Yellow", "Score 50 to 79"),
                        tuple("red", "Red", "Score 0 to 49"),
                        tuple("watch", ReviewLists.WATCH_NAME, ReviewLists.WATCH_RULE));
    }

    @Test
    void review_rejections_listsThoseOfTheLast30DaysLatestFirst() {
        activeCriteria(1, CriteriaFixture.create());
        store(
                vacancies,
                VacancyFixture.create()
                        .withRole("Twenty days")
                        .withDiscoveredAt(NOW.minus(Duration.ofDays(20)))
                        .decided(VacancyStatus.REJECTED));
        store(
                vacancies,
                VacancyFixture.create()
                        .withRole("Ten days")
                        .withDiscoveredAt(NOW.minus(Duration.ofDays(10)))
                        .decided(VacancyStatus.REJECTED));
        store(
                vacancies,
                VacancyFixture.create()
                        .withRole("Forty days")
                        .withDiscoveredAt(NOW.minus(Duration.ofDays(40)))
                        .decided(VacancyStatus.REJECTED));

        Review review = service.review();

        assertThat(review.rejected())
                .extracting(ReviewList::key, ReviewList::name, ReviewServiceTest::roles)
                .containsExactly("rejected", ReviewLists.REJECTED_NAME, List.of("Ten days", "Twenty days"));
        assertThat(keys(review)).doesNotContain("rejected");
    }

    @Test
    void review_vacanciesOfSeveralStatuses_listsOnlyNewOnes() {
        activeCriteria(1, CriteriaFixture.create());
        store(vacancies, VacancyFixture.create().withRole("Rated").rated(Band.GREEN, 1));
        store(vacancies, VacancyFixture.create().withRole("Passed").passed(1));
        store(vacancies, VacancyFixture.create().withRole("Shortlisted").decided(VacancyStatus.SHORTLISTED));
        store(
                vacancies,
                VacancyFixture.create().withRole("Watched").rated(Band.GREEN, 1).watched());

        Review review = service.review();

        assertThat(review.lists())
                .extracting(ReviewList::key, ReviewServiceTest::roles)
                .containsExactly(
                        tuple("green", List.of("Rated")),
                        tuple("yellow", List.of()),
                        tuple("red", List.of()),
                        tuple("watch", List.of("Watched")));
    }

    @Nested
    class WatchList {

        @Test
        void review_watchedVacancyOfWatchedCompany_listsItWithScoreAndCompanyOnlyInWatchList() {
            activeCriteria(1, CriteriaFixture.create());
            Company company = watchedCompany();
            store(
                    vacancies,
                    VacancyFixture.create()
                            .withCompany(company.id(), company.name())
                            .rated(Band.GREEN, 1)
                            .watched());

            Review review = service.review();

            assertThat(list(review, "green").rows()).isEmpty();
            assertThat(list(review, "watch").rows())
                    .singleElement()
                    .satisfies(row -> assertThat(row.company()).isEqualTo(company))
                    .extracting(row -> row.vacancy()
                            .evaluation()
                            .findRating()
                            .orElseThrow()
                            .score())
                    .isEqualTo(new Score(2, 85));
        }

        @Test
        void review_vacancyWatchedByUser_listsItOnlyInWatchList() {
            activeCriteria(1, CriteriaFixture.create());
            store(
                    vacancies,
                    VacancyFixture.create()
                            .withRole("Watched")
                            .rated(Band.GREEN, 1)
                            .watched());

            Review review = service.review();

            assertThat(review.lists())
                    .extracting(ReviewList::key, ReviewServiceTest::roles)
                    .containsExactly(
                            tuple("green", List.of()),
                            tuple("yellow", List.of()),
                            tuple("red", List.of()),
                            tuple("watch", List.of("Watched")));
        }

        @Test
        void review_oneVacancyOfWatchedCompanyUnwatched_listsItInItsBandAndTheNewOneInWatchList() {
            activeCriteria(1, CriteriaFixture.create());
            Company company = watchedCompany();
            store(
                    vacancies,
                    VacancyFixture.create()
                            .withIdAndSource("v1")
                            .withRole("Unwatched")
                            .withCompany(company.id(), company.name())
                            .rated(Band.YELLOW, 1));
            store(
                    vacancies,
                    VacancyFixture.create()
                            .withIdAndSource("v2")
                            .withRole("New")
                            .withCompany(company.id(), company.name())
                            .rated(Band.GREEN, 1)
                            .watched());

            Review review = service.review();

            assertThat(review.lists())
                    .extracting(ReviewList::key, ReviewServiceTest::roles)
                    .containsExactly(
                            tuple("green", List.of()),
                            tuple("yellow", List.of("Unwatched")),
                            tuple("red", List.of()),
                            tuple("watch", List.of("New")));
        }

        @Test
        void review_companyWatchLiftedAfterward_keepsVacancyInWatchList() {
            activeCriteria(1, CriteriaFixture.create());
            Company company = watchedCompany();
            store(
                    vacancies,
                    VacancyFixture.create()
                            .withRole("Kept")
                            .withCompany(company.id(), company.name())
                            .rated(Band.YELLOW, 1)
                            .watched());
            companies.update(CompanyFixture.create()
                    .withId(Objects.requireNonNull(company.id()))
                    .withName(company.name())
                    .build());

            Review review = service.review();

            assertThat(review.lists())
                    .extracting(ReviewList::key, ReviewServiceTest::roles)
                    .containsExactly(
                            tuple("green", List.of()),
                            tuple("yellow", List.of()),
                            tuple("red", List.of()),
                            tuple("watch", List.of("Kept")));
        }

        @Test
        void review_companyWatchedAfterward_keepsVacancyInItsBand() {
            activeCriteria(1, CriteriaFixture.create());
            Company company = companies.insert(
                    CompanyFixture.create().unsaved().withName("Later AG").build());
            store(
                    vacancies,
                    VacancyFixture.create()
                            .withRole("Stays")
                            .withCompany(company.id(), company.name())
                            .rated(Band.GREEN, 1));
            companies.update(CompanyFixture.create()
                    .withId(Objects.requireNonNull(company.id()))
                    .withName(company.name())
                    .withWatch()
                    .build());

            Review review = service.review();

            assertThat(review.lists())
                    .extracting(ReviewList::key, ReviewServiceTest::roles)
                    .containsExactly(
                            tuple("green", List.of("Stays")),
                            tuple("yellow", List.of()),
                            tuple("red", List.of()),
                            tuple("watch", List.of()));
        }
    }

    @Nested
    class PossibleDuplicates {

        private Vacancy original() {
            return store(vacancies, VacancyFixture.create().withRole("Original").rated(Band.GREEN, 1));
        }

        private Vacancy linked(Vacancy original, DuplicateLink.Kind kind, VacancyFixture fixture) {
            return store(
                    vacancies,
                    fixture.withSource("linkedin")
                            .withDuplicateOf(new DuplicateLink(Objects.requireNonNull(original.id()), 0.74, kind)));
        }

        @Test
        void review_doubtfulPair_listsItWithTheOriginal() {
            Vacancy original = original();
            Vacancy duplicate = linked(
                    original,
                    DuplicateLink.Kind.DOUBTFUL,
                    VacancyFixture.create().fetched());

            Review.Duplicates duplicates = service.review().duplicates();

            assertThat(duplicates.pairs()).singleElement().satisfies(pair -> {
                assertThat(pair.vacancy().id()).isEqualTo(duplicate.id());
                assertThat(pair.original().id()).isEqualTo(original.id());
                assertThat(pair.link().similarity()).isEqualTo(0.74);
            });
        }

        @Test
        void review_settingsThreshold_comesWithThePairs() {
            settings.replace(SettingsFixture.create().withDedupThreshold(0.8).build());

            Review.Duplicates duplicates = service.review().duplicates();

            assertThat(duplicates)
                    .extracting(Review.Duplicates::name, Review.Duplicates::threshold)
                    .containsExactly(ReviewLists.DUPLICATES_NAME, 0.8);
        }

        @ParameterizedTest
        @EnumSource(
                value = VacancyStatus.class,
                names = {"FILTERED", "REJECTED", "SHORTLISTED", "CLOSED"})
        void review_pairWhoseLaterVacancyIsDone_isNotListed(VacancyStatus status) {
            linked(
                    original(),
                    DuplicateLink.Kind.DOUBTFUL,
                    VacancyFixture.create().decided(status));

            Review.Duplicates duplicates = service.review().duplicates();

            assertThat(duplicates.pairs()).isEmpty();
        }

        @Test
        void review_parallelVacancies_areNotAPairToDecide() {
            linked(
                    original(),
                    DuplicateLink.Kind.PARALLEL,
                    VacancyFixture.create().fetched());

            Review.Duplicates duplicates = service.review().duplicates();

            assertThat(duplicates.pairs()).isEmpty();
        }

        @Test
        void review_parallelVacancies_bothShowInTheirBand() {
            activeCriteria(1, CriteriaFixture.create());
            linked(
                    original(),
                    DuplicateLink.Kind.PARALLEL,
                    VacancyFixture.create().withRole("Parallel").rated(Band.GREEN, 1));

            Review review = service.review();

            assertThat(roles(list(review, "green"))).containsExactlyInAnyOrder("Original", "Parallel");
        }

        @Test
        void review_oneOfParallelVacanciesRejected_keepsTheOtherInSight() {
            activeCriteria(1, CriteriaFixture.create());
            Vacancy original = original();
            linked(
                    original,
                    DuplicateLink.Kind.PARALLEL,
                    VacancyFixture.create().withRole("Parallel").rated(Band.GREEN, 1));
            new DecisionService(vacancies, applications, criteria, vacancies, new PipelineClock(settings, clock))
                    .decide(Objects.requireNonNull(original.id()), new Decision.Reject("other"), Actor.USER);

            Review review = service.review();

            assertThat(roles(list(review, "green"))).containsExactly("Parallel");
        }
    }

    @Test
    void review_bandRows_higherScoreFirstThenFreshest() {
        activeCriteria(1, CriteriaFixture.create());
        store(
                vacancies,
                VacancyFixture.create()
                        .withRole("Old, 26")
                        .withPostedAt(LocalDate.of(2026, 11, 1))
                        .ratedAs(Rating.scored(List.of(), List.of(1, 2), "Consulting.", new Score(-5, 26)), 1));
        store(
                vacancies,
                VacancyFixture.create()
                        .withRole("New, 11")
                        .withPostedAt(LocalDate.of(2026, 11, 14))
                        .ratedAs(Rating.scored(List.of(), List.of(1, 2, 3, 4), "Everything.", new Score(-8, 11)), 1));
        store(
                vacancies,
                VacancyFixture.create()
                        .withRole("New, 26")
                        .withPostedAt(LocalDate.of(2026, 11, 12))
                        .ratedAs(Rating.scored(List.of(), List.of(1, 2), "Consulting.", new Score(-5, 26)), 1));

        Review review = service.review();

        assertThat(roles(list(review, "red"))).containsExactly("New, 26", "Old, 26", "New, 11");
    }

    @Test
    void review_ratedRow_explainsNumbersWeightsScoreAndFlags() {
        activeCriteria(1, CriteriaFixture.create());
        store(
                vacancies,
                VacancyFixture.create()
                        .ratedAs(Rating.scored(List.of(2), List.of(3), "Java team.", new Score(2, 63)), 1)
                        .withMarks(Mark.of("office"))
                        .withFlags("already_applied"));

        ReviewRow row = list(service.review(), "yellow").rows().getFirst();

        assertThat(row.plus()).containsExactly(new Rule(2, "Java, Spring, Kafka", 3));
        assertThat(row.minus()).containsExactly(new Rule(3, "Commute: 3 office days outside the home city", -1));
        assertThat(row.breakdown()).isEqualTo("+3 Java, Spring, Kafka; -1 Commute = 2, 63/100");
        assertThat(row.flags())
                .containsExactly(
                        new ReviewFlag("office", "Office", false, "Office days not stated"),
                        new ReviewFlag("already_applied", "Already applied to this company", true));
    }

    @Test
    void review_otherMark_isLabelledWithTheAgentsWords() {
        activeCriteria(1, CriteriaFixture.create());
        store(
                vacancies,
                VacancyFixture.create()
                        .ratedAs(Rating.scored(List.of(2), List.of(), "Java team.", new Score(3, 68)), 1)
                        .withMarks(Mark.other("Start date unclear")));

        ReviewRow row = list(service.review(), "yellow").rows().getFirst();

        assertThat(row.flags()).containsExactly(new ReviewFlag("other", "Start date unclear", false));
    }

    @Test
    void review_redFlagMinus_keepsTheTextOfItsRule() {
        activeCriteria(1, CriteriaFixture.create());
        Company.RedFlag recent = new Company.RedFlag("Layoffs of 200", "https://example.org/1", YearMonth.of(2026, 9));
        Company company = companies.insert(
                CompanyFixture.create().unsaved().withRedFlags(recent).build());
        store(
                vacancies,
                VacancyFixture.create()
                        .withCompany(company.id(), company.name())
                        .ratedAs(Rating.scored(List.of(), List.of(3, 5), "Java team.", new Score(-3, 40)), 1)
                        .withMarks(Mark.of("office"), Mark.of("language")));

        ReviewRow row = list(service.review(), "red").rows().getFirst();

        assertThat(row.minus())
                .containsExactly(
                        new Rule(3, "Commute: 3 office days outside the home city", -1),
                        new Rule(5, "Company red flags in the last 12 months", -2));
        assertThat(row.breakdown()).isEqualTo("-1 Commute; -2 Company red flags in the last 12 months = -3, 40/100");
        assertThat(row.redFlags()).containsExactly(recent);
    }

    @Test
    void review_ratedByOlderCriteria_explainsByThatVersion() {
        activeCriteria(1, CriteriaFixture.create().withPlus(new Rule(1, "Lead scope, version 1", 2)));
        activeCriteria(2, CriteriaFixture.create().withPlus(new Rule(1, "Lead scope, version 2", 4)));
        store(vacancies, VacancyFixture.create().rated(Band.GREEN, 1));

        ReviewRow row = list(service.review(), "green").rows().getFirst();

        assertThat(row.plus()).containsExactly(new Rule(1, "Lead scope, version 1", 2));
    }

    @Test
    void review_ratingNotScoredYet_listedUnderItsOldGroupAfterTheBands() {
        activeCriteria(1, CriteriaFixture.create());
        store(vacancies, VacancyFixture.create().ratedAs(new Rating("A", List.of(1), List.of(), "Lead.", null), 1));

        Review review = service.review();

        assertThat(keys(review)).containsExactly("green", "yellow", "red", "A", "watch");
        assertThat(list(review, "A"))
                .extracting(ReviewList::name, ReviewList::rule)
                .containsExactly("Group A", "");
    }

    @Test
    void review_companyWithRedFlags_showsOnlyRecentOnes() {
        activeCriteria(1, CriteriaFixture.create());
        Company.RedFlag recent = new Company.RedFlag("Layoffs", "https://example.org/1", YearMonth.of(2026, 9));
        Company.RedFlag old = new Company.RedFlag("Losses", "https://example.org/2", YearMonth.of(2024, 1));
        Company company = companies.insert(
                CompanyFixture.create().unsaved().withRedFlags(recent, old).build());
        store(
                vacancies,
                VacancyFixture.create()
                        .withCompany(company.id(), company.name())
                        .rated(Band.GREEN, 1));

        ReviewRow row = list(service.review(), "green").rows().getFirst();

        assertThat(row.company()).isEqualTo(company);
        assertThat(row.redFlags()).containsExactly(recent);
    }

    @Test
    void review_hiddenEmployer_hasNoCompany() {
        activeCriteria(1, CriteriaFixture.create());
        store(vacancies, VacancyFixture.create().withCompany(null, null).rated(Band.GREEN, 1));

        ReviewRow row = list(service.review(), "green").rows().getFirst();

        assertThat(row.company()).isNull();
    }

    @Test
    void review_markCriteriaNoLongerHave_keepsItsKeyAsLabel() {
        activeCriteria(1, CriteriaFixture.create().withHardRules(new HardRule("level", "Level", "Junior", null, null)));
        store(
                vacancies,
                VacancyFixture.create()
                        .ratedAs(Rating.scored(List.of(), List.of(), "Unclear.", new Score(0, 53)), 1)
                        .withMarks(Mark.of("office")));

        ReviewRow row = list(service.review(), "yellow").rows().getFirst();

        assertThat(row.flags()).containsExactly(new ReviewFlag("office", "office", false));
    }

    @Test
    void review_criteriaVersion_isTheActiveOne() {
        activeCriteria(1, CriteriaFixture.create());
        activeCriteria(2, CriteriaFixture.create());

        Review review = service.review();

        assertThat(review.criteriaVersion()).isEqualTo(2);
    }

    @Test
    void review_noCriteria_listsBandsAndWatch() {
        store(vacancies, VacancyFixture.create().rated(Band.GREEN, 1));

        Review review = service.review();

        assertThat(keys(review)).containsExactly("green", "yellow", "red", "watch");
        assertThat(review.criteriaVersion()).isNull();
    }

    @Test
    void review_applications_countedThisMonthAndInTotal() {
        applications.insert(ApplicationFixture.create()
                .withAppliedAt(LocalDate.of(2026, 11, 1))
                .build());
        applications.insert(ApplicationFixture.create()
                .withVacancyId("vacancy-2")
                .withAppliedAt(LocalDate.of(2026, 11, 14))
                .build());
        applications.insert(ApplicationFixture.create()
                .withVacancyId("vacancy-3")
                .withAppliedAt(LocalDate.of(2026, 10, 31))
                .build());

        Review review = service.review();

        assertThat(review)
                .extracting(Review::applicationsThisMonth, Review::applicationsTotal)
                .containsExactly(2, 3);
    }

    @Test
    void review_collectRuns_lastOfEachSourceThatHasOne() {
        sources.save(SourceConfigFixture.create().withId("jobsch").build());
        sources.save(SourceConfigFixture.create().withId("linkedin").build());
        runs.insert(RunFixture.collect()
                .withoutLaunch()
                .startedAt(NOW.minusSeconds(7200))
                .succeededAt(NOW.minusSeconds(7000))
                .build());
        Run last = runs.insert(RunFixture.collect()
                .withoutLaunch()
                .startedAt(NOW.minusSeconds(3600))
                .build());

        Review review = service.review();

        assertThat(review.lastCollects()).extracting(Run::id).containsExactly(last.id());
    }
}
