package io.github.akolpako.jobscrawler.application.evaluation;

import static io.github.akolpako.jobscrawler.application.fake.StoredVacancies.store;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.catchThrowable;
import static org.assertj.core.api.Assertions.catchThrowableOfType;
import static org.assertj.core.api.Assertions.tuple;

import io.github.akolpako.jobscrawler.application.company.CompanyFacts;
import io.github.akolpako.jobscrawler.application.fake.FakeApplicationRepository;
import io.github.akolpako.jobscrawler.application.fake.FakeCompanyRepository;
import io.github.akolpako.jobscrawler.application.fake.FakeCriteriaRepository;
import io.github.akolpako.jobscrawler.application.fake.FakePlaceRepository;
import io.github.akolpako.jobscrawler.application.fake.FakeRunRepository;
import io.github.akolpako.jobscrawler.application.fake.FakeSettingsRepository;
import io.github.akolpako.jobscrawler.application.fake.FakeSourceConfigRepository;
import io.github.akolpako.jobscrawler.application.fake.FakeTownRepository;
import io.github.akolpako.jobscrawler.application.fake.FakeVacancyRepository;
import io.github.akolpako.jobscrawler.application.fake.ForwardingRunRepository;
import io.github.akolpako.jobscrawler.application.fake.ForwardingVacancyRepository;
import io.github.akolpako.jobscrawler.application.fake.MutableClock;
import io.github.akolpako.jobscrawler.application.place.CityPlacesService;
import io.github.akolpako.jobscrawler.application.place.PlaceStores;
import io.github.akolpako.jobscrawler.application.place.SourceCountries;
import io.github.akolpako.jobscrawler.application.place.SpellingQueue;
import io.github.akolpako.jobscrawler.application.port.in.evaluation.Batch;
import io.github.akolpako.jobscrawler.application.port.in.evaluation.BuiltInTake;
import io.github.akolpako.jobscrawler.application.port.in.evaluation.CriteriaChangedException;
import io.github.akolpako.jobscrawler.application.port.in.evaluation.CriteriaNotConfiguredException;
import io.github.akolpako.jobscrawler.application.port.in.evaluation.EvaluationActivity;
import io.github.akolpako.jobscrawler.application.port.in.evaluation.EvaluationStage;
import io.github.akolpako.jobscrawler.application.port.in.evaluation.FilterSubmission;
import io.github.akolpako.jobscrawler.application.port.in.evaluation.RatingSubmission;
import io.github.akolpako.jobscrawler.application.port.in.evaluation.Submitted;
import io.github.akolpako.jobscrawler.application.port.in.evaluation.UnknownBatchException;
import io.github.akolpako.jobscrawler.application.port.in.evaluation.VerdictsRefusedException;
import io.github.akolpako.jobscrawler.application.port.in.place.PlaceAnswer;
import io.github.akolpako.jobscrawler.application.port.in.place.SpellingAnswer;
import io.github.akolpako.jobscrawler.application.port.in.place.SpellingBatch;
import io.github.akolpako.jobscrawler.application.port.in.place.SpellingOutcome;
import io.github.akolpako.jobscrawler.application.port.out.evaluation.CriteriaRepository;
import io.github.akolpako.jobscrawler.application.port.out.run.RunRepository;
import io.github.akolpako.jobscrawler.application.port.out.shared.ConcurrentUpdateException;
import io.github.akolpako.jobscrawler.application.port.out.shared.Paging;
import io.github.akolpako.jobscrawler.application.port.out.shared.StoreRefusal;
import io.github.akolpako.jobscrawler.application.port.out.vacancy.VacancyRepository;
import io.github.akolpako.jobscrawler.application.shared.PipelineClock;
import io.github.akolpako.jobscrawler.domain.assertion.RunAssert;
import io.github.akolpako.jobscrawler.domain.assertion.RunsAssert;
import io.github.akolpako.jobscrawler.domain.assertion.VacancyAssert;
import io.github.akolpako.jobscrawler.domain.company.Company;
import io.github.akolpako.jobscrawler.domain.company.Company.RedFlag;
import io.github.akolpako.jobscrawler.domain.evaluation.Band;
import io.github.akolpako.jobscrawler.domain.evaluation.FilterResult.Verdict;
import io.github.akolpako.jobscrawler.domain.evaluation.FilterVerdict;
import io.github.akolpako.jobscrawler.domain.evaluation.Rating;
import io.github.akolpako.jobscrawler.domain.evaluation.RatingRejection;
import io.github.akolpako.jobscrawler.domain.evaluation.RatingVerdict;
import io.github.akolpako.jobscrawler.domain.evaluation.Score;
import io.github.akolpako.jobscrawler.domain.fixture.ApplicationFixture;
import io.github.akolpako.jobscrawler.domain.fixture.CompanyFixture;
import io.github.akolpako.jobscrawler.domain.fixture.CriteriaFixture;
import io.github.akolpako.jobscrawler.domain.fixture.FilterResultFixture;
import io.github.akolpako.jobscrawler.domain.fixture.Journeys;
import io.github.akolpako.jobscrawler.domain.fixture.PlaceAliasFixture;
import io.github.akolpako.jobscrawler.domain.fixture.PlaceFixture;
import io.github.akolpako.jobscrawler.domain.fixture.RunFixture;
import io.github.akolpako.jobscrawler.domain.fixture.SourceConfigFixture;
import io.github.akolpako.jobscrawler.domain.fixture.VacancyFixture;
import io.github.akolpako.jobscrawler.domain.place.AliasState;
import io.github.akolpako.jobscrawler.domain.place.CityPlaces;
import io.github.akolpako.jobscrawler.domain.place.Place;
import io.github.akolpako.jobscrawler.domain.place.PlaceAlias;
import io.github.akolpako.jobscrawler.domain.place.PlaceStep;
import io.github.akolpako.jobscrawler.domain.run.Run;
import io.github.akolpako.jobscrawler.domain.run.RunCounters;
import io.github.akolpako.jobscrawler.domain.run.RunStage;
import io.github.akolpako.jobscrawler.domain.run.RunStatus;
import io.github.akolpako.jobscrawler.domain.shared.Actor;
import io.github.akolpako.jobscrawler.domain.shared.InvalidValueException;
import io.github.akolpako.jobscrawler.domain.vacancy.Lease;
import io.github.akolpako.jobscrawler.domain.vacancy.Vacancy;
import io.github.akolpako.jobscrawler.domain.vacancy.VacancyStatus;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Stream;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.junit.jupiter.params.provider.ValueSource;

class EvaluationServiceTest {

    private static final Instant NOW = Instant.parse("2026-11-15T08:00:00Z");
    private static final Duration PAST_LEASE = Duration.ofMinutes(31);
    private static final FilterVerdict PASS = new FilterVerdict(Verdict.PASS, List.of(), List.of());
    private static final int LOST_TO_ANOTHER_INSTANCE = 3;
    private static final String BUILT_IN_RUN_ID = "built-in-1";
    private static final FilterVerdict REJECT_LANGUAGE = new FilterVerdict(
            Verdict.REJECT, List.of(FilterResultFixture.rule("language", "German is a plus")), List.of());
    private static final FilterVerdict REJECT_UNQUOTED = new FilterVerdict(
            Verdict.REJECT, List.of(FilterResultFixture.rule("language", "Fluent Romansh")), List.of());
    private static final FilterVerdict REJECT_UNKNOWN_RULE = new FilterVerdict(
            Verdict.REJECT, List.of(FilterResultFixture.rule("shoe_size", "German is a plus")), List.of());
    private static final RatingVerdict LEAD_AND_JAVA = new RatingVerdict(List.of(1, 2), List.of(), List.of(), "Lead.");

    private final FakeVacancyRepository vacancies = new FakeVacancyRepository();
    private final FakeCompanyRepository companies = new FakeCompanyRepository();
    private final FakeCriteriaRepository criteria = new FakeCriteriaRepository();
    private final FakeApplicationRepository applications = new FakeApplicationRepository();
    private final FakeRunRepository runs = new FakeRunRepository();
    private final MutableClock clock = new MutableClock(NOW);
    private final PipelineClock pipelineClock = new PipelineClock(new FakeSettingsRepository(), clock);
    private final CompanyFacts companyFacts = new CompanyFacts(companies, applications, pipelineClock);
    private final FakePlaceRepository places = new FakePlaceRepository();
    private final FakeSourceConfigRepository sources = new FakeSourceConfigRepository();
    private final EvaluationService service = service(vacancies, criteria);

    @BeforeEach
    void activeCriteria() {
        criteria.insert(CriteriaFixture.create().firstVersion(NOW));
    }

    private EvaluationService service(VacancyRepository stored, CriteriaRepository judgedBy) {
        return service(stored, judgedBy, runs);
    }

    private EvaluationService service(VacancyRepository stored, CriteriaRepository judgedBy, RunRepository journal) {
        return new EvaluationService(
                new EvaluationStores(stored, judgedBy, journal),
                companyFacts,
                new SpellingQueue(
                        new PlaceStores(places, stored, sources),
                        new FakeTownRepository().downloads(places, clock),
                        new SourceCountries(Map.of("hhru", Set.of("RU"))),
                        clock),
                new CityPlacesService(places),
                clock);
    }

    private String fetched(LocalDate postedAt) {
        return store(vacancies, VacancyFixture.create().withPostedAt(postedAt).fetched())
                .id();
    }

    private String fetchedAs(String role, LocalDate postedAt) {
        return store(
                        vacancies,
                        VacancyFixture.create()
                                .withRole(role)
                                .withPostedAt(postedAt)
                                .fetched())
                .id();
    }

    private String fetched() {
        return fetched(LocalDate.of(2026, 11, 13));
    }

    private String passed(Company company, LocalDate postedAt) {
        return store(
                        vacancies,
                        VacancyFixture.create()
                                .withCompany(company.id(), company.name())
                                .withPostedAt(postedAt)
                                .passed(1))
                .id();
    }

    private Company company(CompanyFixture fixture) {
        return companies.insert(fixture.unsaved().build());
    }

    private Batch batch(EvaluationStage stage, int size) {
        return service.nextBatch(stage, size, null).orElseThrow();
    }

    private static List<String> ids(Batch batch) {
        return batch.vacancies().stream().map(Vacancy::id).toList();
    }

    private List<Run> journal() {
        return runs.findRecent(new Paging(0, 50)).items();
    }

    private static FilterSubmission pass(String vacancyId) {
        return new FilterSubmission(vacancyId, VacancyFixture.ROLE, PASS);
    }

    private static FilterSubmission reject(String vacancyId) {
        return new FilterSubmission(vacancyId, VacancyFixture.ROLE, REJECT_LANGUAGE);
    }

    @Nested
    class FilterBatches {

        @Test
        void nextBatch_fetched_leasesFreshestFirstUpToSize() {
            fetched(LocalDate.of(2026, 11, 10));
            String fresh = fetched(LocalDate.of(2026, 11, 13));
            String middle = fetched(LocalDate.of(2026, 11, 12));

            Batch batch = batch(EvaluationStage.FILTER, 2);

            assertThat(ids(batch)).containsExactly(fresh, middle);
        }

        @Test
        void nextBatch_nothingWaits_isEmpty() {
            store(vacancies, VacancyFixture.create().passed(1));

            assertThat(service.nextBatch(EvaluationStage.FILTER, 10, null)).isEmpty();
        }

        @Test
        void nextBatch_leasedVacancies_areNotHandedOutTwice() {
            fetched(LocalDate.of(2026, 11, 13));
            String second = fetched(LocalDate.of(2026, 11, 12));
            batch(EvaluationStage.FILTER, 1);

            Batch next = batch(EvaluationStage.FILTER, 10);

            assertThat(ids(next)).containsExactly(second);
        }

        @Test
        void nextBatch_leaseRanOut_handsVacanciesOutAgain() {
            String id = fetched();
            batch(EvaluationStage.FILTER, 10);
            clock.advance(PAST_LEASE);

            Batch again = batch(EvaluationStage.FILTER, 10);

            assertThat(ids(again)).containsExactly(id);
        }

        @Test
        void nextBatch_vacancy_storesLeaseInIt() {
            String id = fetched();

            Batch batch = batch(EvaluationStage.FILTER, 10);

            assertThat(vacancies.get(id).lease())
                    .isEqualTo(new Lease(batch.id(), VacancyStatus.FETCHED, 1, Instant.parse("2026-11-15T08:30:00Z")));
        }

        @Test
        void nextBatch_afterRestart_keepsLeasedVacanciesOut() {
            fetched(LocalDate.of(2026, 11, 13));
            String second = fetched(LocalDate.of(2026, 11, 12));
            batch(EvaluationStage.FILTER, 1);
            EvaluationService restarted = service(vacancies, criteria);

            Batch next = restarted.nextBatch(EvaluationStage.FILTER, 10, null).orElseThrow();

            assertThat(ids(next)).containsExactly(second);
        }

        @Test
        void submitFilter_afterRestart_acceptsBatch() {
            String id = fetched();
            Batch batch = batch(EvaluationStage.FILTER, 10);
            EvaluationService restarted = service(vacancies, criteria);

            Submitted submitted = restarted.submitFilter(batch.id(), List.of(pass(id)));

            assertThat(submitted.accepted()).extracting(Vacancy::status).containsExactly(VacancyStatus.PASSED);
        }

        @Test
        void nextBatch_vacancyTakenByOtherBatchMeanwhile_passesItOver() {
            String first = fetched(LocalDate.of(2026, 11, 13));
            String second = fetched(LocalDate.of(2026, 11, 12));
            EvaluationService racing = service(new AnotherInstanceWritesFirst(vacancies, first), criteria);

            Batch batch = racing.nextBatch(EvaluationStage.FILTER, 10, null).orElseThrow();

            assertThat(ids(batch)).containsExactly(second);
        }

        @Test
        void nextBatch_everyVacancyReadTakenByOtherBatches_readsQueueAgain() {
            fetched(LocalDate.of(2026, 11, 13));
            fetched(LocalDate.of(2026, 11, 12));
            fetched(LocalDate.of(2026, 11, 11));
            String oldest = fetched(LocalDate.of(2026, 11, 10));
            EvaluationService racing = service(new AnotherInstanceLeasesFirst(vacancies), criteria);

            Batch batch = racing.nextBatch(EvaluationStage.FILTER, 1, null).orElseThrow();

            assertThat(ids(batch)).containsExactly(oldest);
        }

        @Test
        void criteriaChanged_leaseOfOldCriteria_isNotLive() {
            String id = fetched();
            batch(EvaluationStage.FILTER, 10);
            criteria.insert(criteria.findActive()
                    .orElseThrow()
                    .next(CriteriaFixture.create().build(), NOW));

            Batch again = batch(EvaluationStage.FILTER, 10);

            assertThat(ids(again)).containsExactly(id);
        }

        @Test
        void nextBatch_recognisedCity_carriesItsPlaces() {
            Place country = places.insert(PlaceFixture.country().unsaved().build());
            Vacancy vacancy = store(
                    vacancies,
                    VacancyFixture.create().withPlaceIds(country.id()).fetched());

            Batch batch = batch(EvaluationStage.FILTER, 10);

            assertThat(batch.placesOf(vacancy))
                    .isEqualTo(new CityPlaces.Located(List.of(new CityPlaces.PlacePath(country, List.of()))));
        }

        @Test
        void nextBatch_batch_carriesActiveCriteriaAndLeaseEnd() {
            fetched();

            Batch batch = batch(EvaluationStage.FILTER, 10);

            assertThat(batch)
                    .extracting(b -> b.criteria().version(), Batch::leasedUntil, Batch::stage)
                    .containsExactly(1, Instant.parse("2026-11-15T08:30:00Z"), EvaluationStage.FILTER);
        }

        @Test
        void nextBatch_longTexts_stopsBeforeTextLimit() {
            String text = "x".repeat(EvaluationService.MAX_BATCH_TEXT / 3);
            String first = store(
                            vacancies,
                            VacancyFixture.create()
                                    .withText(text)
                                    .withPostedAt(LocalDate.of(2026, 11, 13))
                                    .fetched())
                    .id();
            String second = store(
                            vacancies,
                            VacancyFixture.create()
                                    .withText(text)
                                    .withPostedAt(LocalDate.of(2026, 11, 12))
                                    .fetched())
                    .id();
            String third = store(
                            vacancies,
                            VacancyFixture.create()
                                    .withText(text)
                                    .withPostedAt(LocalDate.of(2026, 11, 11))
                                    .fetched())
                    .id();
            store(
                    vacancies,
                    VacancyFixture.create()
                            .withText(text + "y")
                            .withPostedAt(LocalDate.of(2026, 11, 10))
                            .fetched());

            Batch batch = batch(EvaluationStage.FILTER, 10);

            assertThat(ids(batch)).containsExactly(first, second, third);
        }

        @Test
        void nextBatch_firstTextOverLimit_takesItAlone() {
            String huge = store(
                            vacancies,
                            VacancyFixture.create()
                                    .withText("x".repeat(EvaluationService.MAX_BATCH_TEXT + 1))
                                    .withPostedAt(LocalDate.of(2026, 11, 13))
                                    .fetched())
                    .id();
            fetched(LocalDate.of(2026, 11, 12));

            Batch batch = batch(EvaluationStage.FILTER, 10);

            assertThat(ids(batch)).containsExactly(huge);
        }

        @Test
        void nextBatch_noCriteria_throws() {
            EvaluationService withoutCriteria = service(vacancies, new FakeCriteriaRepository());

            assertThatThrownBy(() -> withoutCriteria.nextBatch(EvaluationStage.FILTER, 10, null))
                    .isInstanceOf(CriteriaNotConfiguredException.class);
        }

        @ParameterizedTest
        @ValueSource(ints = {0, 51})
        void nextBatch_sizeOutOfRange_throws(int size) {
            assertThatThrownBy(() -> service.nextBatch(EvaluationStage.FILTER, size, null))
                    .isInstanceOf(InvalidValueException.class);
        }
    }

    @Nested
    class RatingBatches {

        @Test
        void nextBatch_companyWithMoreVacanciesThanSize_takesThemAll() {
            Company company = company(CompanyFixture.create());
            String first = passed(company, LocalDate.of(2026, 11, 13));
            String second = passed(company, LocalDate.of(2026, 11, 12));
            String third = passed(company, LocalDate.of(2026, 11, 11));

            Batch batch = batch(EvaluationStage.RATING, 2);

            assertThat(ids(batch)).containsExactly(first, second, third);
        }

        @Test
        void nextBatch_companyLargerThanMoneyLeftPaysFor_leasesNothing() {
            Company company = company(CompanyFixture.create());
            String first = passed(company, LocalDate.of(2026, 11, 13));
            String second = passed(company, LocalDate.of(2026, 11, 12));
            String third = passed(company, LocalDate.of(2026, 11, 11));

            Batch tooCostly = service.nextBatch(
                            EvaluationStage.RATING, 2, null, Set.of(), new BuiltInTake(BUILT_IN_RUN_ID, 2))
                    .orElseThrow();

            assertThat(tooCostly.vacancies()).isEmpty();
            assertThat(journal()).isEmpty();
            assertThat(ids(batch(EvaluationStage.RATING, 10))).containsExactly(first, second, third);
        }

        @Test
        void nextBatch_companyAlsoWaitingBehindFresherOnes_takesItWhole() {
            Company first = company(CompanyFixture.create().withName("First AG"));
            String freshest = passed(first, LocalDate.of(2026, 11, 13));
            passed(company(CompanyFixture.create().withName("Second AG")), LocalDate.of(2026, 11, 12));
            passed(company(CompanyFixture.create().withName("Third AG")), LocalDate.of(2026, 11, 11));
            passed(company(CompanyFixture.create().withName("Fourth AG")), LocalDate.of(2026, 11, 10));
            String oldest = passed(first, LocalDate.of(2026, 11, 1));

            Batch batch = batch(EvaluationStage.RATING, 1);

            assertThat(ids(batch)).containsExactly(freshest, oldest);
        }

        @Test
        void nextBatch_nextCompanyDoesNotFit_stopsBeforeIt() {
            Company small = company(CompanyFixture.create().withName("Small AG"));
            Company large = company(CompanyFixture.create().withName("Large AG"));
            String fresh = passed(small, LocalDate.of(2026, 11, 13));
            passed(large, LocalDate.of(2026, 11, 12));
            passed(large, LocalDate.of(2026, 11, 11));

            Batch batch = batch(EvaluationStage.RATING, 2);

            assertThat(ids(batch)).containsExactly(fresh);
        }

        @Test
        void nextBatch_rating_carriesCompaniesOfItsVacancies() {
            Company company = company(CompanyFixture.create());
            passed(company, LocalDate.of(2026, 11, 13));

            Batch batch = batch(EvaluationStage.RATING, 10);

            assertThat(batch.companies()).extracting(Company::id).containsExactly(company.id());
        }

        @Test
        void nextBatch_watchedCompany_handsOutItsVacancyWithTheCompany() {
            Company watched = company(CompanyFixture.create().withWatch());
            String id = passed(watched, LocalDate.of(2026, 11, 13));

            Batch batch = batch(EvaluationStage.RATING, 10);

            assertThat(ids(batch)).containsExactly(id);
            assertThat(batch.companies()).extracting(Company::id).containsExactly(watched.id());
        }

        @Test
        void nextBatch_filteredWithOlderCriteria_isNotRated() {
            Company company = company(CompanyFixture.create());
            passed(company, LocalDate.of(2026, 11, 13));
            criteria.insert(criteria.findActive()
                    .orElseThrow()
                    .next(CriteriaFixture.create().build(), NOW));

            assertThat(service.nextBatch(EvaluationStage.RATING, 10, null)).isEmpty();
        }

        @Test
        void nextBatch_filteredWithOlderCriteria_sendsVacancyBackToFilters() {
            Company company = company(CompanyFixture.create());
            String id = passed(company, LocalDate.of(2026, 11, 13));
            criteria.insert(criteria.findActive()
                    .orElseThrow()
                    .next(CriteriaFixture.create().build(), NOW));

            service.nextBatch(EvaluationStage.RATING, 10, null);

            assertThat(ids(batch(EvaluationStage.FILTER, 10))).containsExactly(id);
        }

        @Test
        void submitRating_batchBesideVacancyOfOlderCriteria_isStored() {
            Company stale = company(CompanyFixture.create().withName("Stale AG"));
            passed(stale, LocalDate.of(2026, 11, 13));
            criteria.insert(criteria.findActive()
                    .orElseThrow()
                    .next(CriteriaFixture.create().build(), NOW));
            Company current = company(CompanyFixture.create().withName("Current AG"));
            String id = store(
                            vacancies,
                            VacancyFixture.create()
                                    .withCompany(current.id(), current.name())
                                    .withPostedAt(LocalDate.of(2026, 11, 12))
                                    .passed(2))
                    .id();
            Batch batch = batch(EvaluationStage.RATING, 10);

            Submitted submitted = service.submitRating(batch.id(), List.of(new RatingSubmission(id, LEAD_AND_JAVA)));

            assertThat(submitted.accepted()).extracting(Vacancy::status).containsExactly(VacancyStatus.NEW);
        }
    }

    @Nested
    class SubmitFilter {

        @Test
        void submitFilter_pass_storesPassed() {
            String id = fetched();
            Batch batch = batch(EvaluationStage.FILTER, 10);

            service.submitFilter(batch.id(), List.of(pass(id)));

            VacancyAssert.assertThat(vacancies.get(id)).hasStatus(VacancyStatus.PASSED);
        }

        @Test
        void submitFilter_rejectWithQuoteInText_storesFiltered() {
            String id = fetched();
            Batch batch = batch(EvaluationStage.FILTER, 10);
            FilterVerdict reject = new FilterVerdict(
                    Verdict.REJECT, List.of(FilterResultFixture.rule("language", "German is a plus")), List.of());

            service.submitFilter(batch.id(), List.of(new FilterSubmission(id, VacancyFixture.ROLE, reject)));

            VacancyAssert.assertThat(vacancies.get(id)).hasStatus(VacancyStatus.FILTERED);
        }

        @Test
        void submitFilter_oneVerdictInvalid_storesNone() {
            String valid = fetched(LocalDate.of(2026, 11, 13));
            String invalid = fetched(LocalDate.of(2026, 11, 12));
            Batch batch = batch(EvaluationStage.FILTER, 10);
            FilterVerdict unknownCriterion =
                    new FilterVerdict(Verdict.REJECT, List.of(FilterResultFixture.rule("salary", "German")), List.of());

            assertThatThrownBy(() -> service.submitFilter(
                            batch.id(),
                            List.of(pass(valid), new FilterSubmission(invalid, VacancyFixture.ROLE, unknownCriterion))))
                    .isInstanceOf(InvalidValueException.class)
                    .hasMessageStartingWith("Vacancy " + invalid + ": Unknown hard rule: salary");
            VacancyAssert.assertThat(vacancies.get(valid)).hasStatus(VacancyStatus.FETCHED);
        }

        @Test
        void submitFilter_roleWrittenDifferently_isAccepted() {
            String id = fetchedAs("Senior \u201cJava\u201d Engineer \u2013 Pay\u00ADments", LocalDate.of(2026, 11, 13));
            Batch batch = batch(EvaluationStage.FILTER, 10);

            service.submitFilter(
                    batch.id(),
                    List.of(new FilterSubmission(id, "  senior\u00A0\"JAVA\"  engineer - payments ", PASS)));

            VacancyAssert.assertThat(vacancies.get(id)).hasStatus(VacancyStatus.PASSED);
        }

        @Test
        void submitFilter_roleOfAnotherVacancyOfBatch_storesNone() {
            String java = fetchedAs("Java Engineer", LocalDate.of(2026, 11, 13));
            String data = fetchedAs("Data Analyst", LocalDate.of(2026, 11, 12));
            Batch batch = batch(EvaluationStage.FILTER, 10);
            FilterVerdict reject = new FilterVerdict(
                    Verdict.REJECT, List.of(FilterResultFixture.rule("language", "German is a plus")), List.of());

            assertThatThrownBy(() -> service.submitFilter(
                            batch.id(),
                            List.of(
                                    new FilterSubmission(java, "Data Analyst", reject),
                                    new FilterSubmission(data, "Java Engineer", PASS))))
                    .isInstanceOf(InvalidValueException.class)
                    .hasMessage("Vacancy " + java + ": the role does not match the vacancy with this id; check "
                            + "which vacancy this verdict is for");
            VacancyAssert.assertThat(vacancies.get(java)).hasStatus(VacancyStatus.FETCHED);
            VacancyAssert.assertThat(vacancies.get(data)).hasStatus(VacancyStatus.FETCHED);
        }

        @ParameterizedTest
        @ValueSource(strings = {"", "  "})
        void submitFilter_roleMissing_storesNone(String role) {
            String id = fetched();
            Batch batch = batch(EvaluationStage.FILTER, 10);

            assertThatThrownBy(() -> service.submitFilter(batch.id(), List.of(new FilterSubmission(id, role, PASS))))
                    .isInstanceOf(InvalidValueException.class)
                    .hasMessageStartingWith("Vacancy " + id + ": the role does not match");
            VacancyAssert.assertThat(vacancies.get(id)).hasStatus(VacancyStatus.FETCHED);
        }

        @Test
        void submitFilter_vacancyNotInBatch_storesNone() {
            String inBatch = fetched(LocalDate.of(2026, 11, 13));
            String outside = fetched(LocalDate.of(2026, 11, 12));
            Batch batch = batch(EvaluationStage.FILTER, 1);

            assertThatThrownBy(() -> service.submitFilter(batch.id(), List.of(pass(inBatch), pass(outside))))
                    .isInstanceOf(InvalidValueException.class)
                    .hasMessage("Vacancies not in the batch or already submitted: [" + outside + "]; nothing was "
                            + "stored. The batch still waits for: [" + inBatch + "]");
            VacancyAssert.assertThat(vacancies.get(inBatch)).hasStatus(VacancyStatus.FETCHED);
        }

        @Test
        void submitFilter_sameVacancyTwice_throws() {
            String id = fetched();
            Batch batch = batch(EvaluationStage.FILTER, 10);

            assertThatThrownBy(() -> service.submitFilter(batch.id(), List.of(pass(id), pass(id))))
                    .isInstanceOf(InvalidValueException.class)
                    .hasMessageContaining("more than once");
        }

        @Test
        void submitFilter_alreadySubmitted_throws() {
            String first = fetched(LocalDate.of(2026, 11, 13));
            fetched(LocalDate.of(2026, 11, 12));
            Batch batch = batch(EvaluationStage.FILTER, 10);
            service.submitFilter(batch.id(), List.of(pass(first)));

            assertThatThrownBy(() -> service.submitFilter(batch.id(), List.of(pass(first))))
                    .isInstanceOf(InvalidValueException.class);
        }

        @Test
        void submitFilter_unknownBatch_throws() {
            String id = fetched();

            assertThatThrownBy(() -> service.submitFilter("no-such-batch", List.of(pass(id))))
                    .isInstanceOf(UnknownBatchException.class);
        }

        @Test
        void submitFilter_leaseRanOut_throws() {
            String id = fetched();
            Batch batch = batch(EvaluationStage.FILTER, 10);
            clock.advance(PAST_LEASE);

            assertThatThrownBy(() -> service.submitFilter(batch.id(), List.of(pass(id))))
                    .isInstanceOf(UnknownBatchException.class);
        }

        @Test
        void submitFilter_ratingBatch_throws() {
            String id = passed(company(CompanyFixture.create()), LocalDate.of(2026, 11, 13));
            Batch batch = batch(EvaluationStage.RATING, 10);

            assertThatThrownBy(() -> service.submitFilter(batch.id(), List.of(pass(id))))
                    .isInstanceOf(UnknownBatchException.class);
        }

        @Test
        void submitFilter_criteriaChanged_throws() {
            String id = fetched();
            Batch batch = batch(EvaluationStage.FILTER, 10);
            criteria.insert(batch.criteria().next(CriteriaFixture.create().build(), NOW));

            assertThatThrownBy(() -> service.submitFilter(batch.id(), List.of(pass(id))))
                    .isInstanceOf(CriteriaChangedException.class);
        }

        @Test
        void submitFilter_criteriaChanged_releasesVacancies() {
            String id = fetched();
            Batch batch = batch(EvaluationStage.FILTER, 10);
            criteria.insert(batch.criteria().next(CriteriaFixture.create().build(), NOW));
            catchThrowable(() -> service.submitFilter(batch.id(), List.of(pass(id))));

            Batch next = batch(EvaluationStage.FILTER, 10);

            assertThat(ids(next)).containsExactly(id);
        }

        @Test
        void submitFilter_vacancyLeftQueueMeanwhile_isSkipped() {
            String id = fetched();
            Batch batch = batch(EvaluationStage.FILTER, 10);
            Vacancy blocked = vacancies.get(id);
            blocked.filterOutBlocked(NOW);
            vacancies.update(blocked);

            Submitted submitted = service.submitFilter(batch.id(), List.of(pass(id)));

            assertThat(submitted)
                    .extracting(Submitted::accepted, Submitted::skipped, Submitted::pending)
                    .containsExactly(List.of(), List.of(id), 0);
        }

        @Test
        void submitFilter_vacancyChangedBetweenCheckAndWrite_isReadAgain() {
            String id = fetched();
            Batch batch = batch(EvaluationStage.FILTER, 10);
            EvaluationService racing = service(new AnotherInstanceWritesFirst(vacancies, id), criteria);

            Submitted submitted = racing.submitFilter(batch.id(), List.of(pass(id)));

            assertThat(submitted.accepted()).extracting(Vacancy::status).containsExactly(VacancyStatus.PASSED);
        }

        @Test
        void submitFilter_accepted_releasesLease() {
            String id = fetched();
            Batch batch = batch(EvaluationStage.FILTER, 10);

            service.submitFilter(batch.id(), List.of(pass(id)));

            assertThat(vacancies.get(id).lease()).isNull();
        }

        @Test
        void submitFilter_partOfBatch_keepsRestLeased() {
            String first = fetched(LocalDate.of(2026, 11, 13));
            fetched(LocalDate.of(2026, 11, 12));
            Batch batch = batch(EvaluationStage.FILTER, 10);

            Submitted submitted = service.submitFilter(batch.id(), List.of(pass(first)));

            assertThat(submitted.pending()).isEqualTo(1);
            assertThat(service.nextBatch(EvaluationStage.FILTER, 10, null)).isEmpty();
        }
    }

    @Nested
    class SubmitRating {

        private Vacancy rate(Company company) {
            String id = passed(company, LocalDate.of(2026, 11, 13));
            Batch batch = batch(EvaluationStage.RATING, 10);
            service.submitRating(batch.id(), List.of(new RatingSubmission(id, LEAD_AND_JAVA)));
            return vacancies.get(id);
        }

        @Test
        void submitRating_rating_storesNewWithServerScore() {
            Company company = company(CompanyFixture.create());

            Vacancy rated = rate(company);

            VacancyAssert.assertThat(rated)
                    .hasStatus(VacancyStatus.NEW)
                    .evaluation()
                    .hasRating(Rating.scored(List.of(1, 2), List.of(), "Lead.", new Score(5, 79)));
        }

        @Test
        void submitRating_watchedCompany_storesNewInTheBandOfItsScore() {
            Company company = company(CompanyFixture.create().withWatch());

            Vacancy rated = rate(company);

            VacancyAssert.assertThat(rated)
                    .hasStatus(VacancyStatus.NEW)
                    .evaluation()
                    .hasRating(Rating.scored(List.of(1, 2), List.of(), "Lead.", new Score(5, 79)));
        }

        @Test
        void submitRating_watchedCompany_putsItOnWatchList() {
            Company company = company(CompanyFixture.create().withWatch());

            Vacancy rated = rate(company);

            VacancyAssert.assertThat(rated).isWatched();
        }

        @Test
        void submitRating_companyNotWatched_leavesItOffWatchList() {
            Company company = company(CompanyFixture.create());

            Vacancy rated = rate(company);

            VacancyAssert.assertThat(rated).isNotWatched();
        }

        @Test
        void submitRating_ratedAgainAfterUserUnwatched_staysOffWatchList() {
            Company company = company(CompanyFixture.create().withWatch());
            String id = store(
                            vacancies,
                            new Journeys()
                                    .discovered("Lead Engineer", company.id(), company.name(), NOW)
                                    .rated(Band.GREEN)
                                    .watched()
                                    .unwatched()
                                    .returnedToEvaluation()
                                    .passed())
                    .id();
            Batch batch = batch(EvaluationStage.RATING, 10);

            service.submitRating(batch.id(), List.of(new RatingSubmission(id, LEAD_AND_JAVA)));

            VacancyAssert.assertThat(vacancies.get(id))
                    .hasStatus(VacancyStatus.NEW)
                    .isNotWatched();
        }

        @Test
        void submitRating_companyWithRecentRedFlag_scoresOnlyWhatTheAgentMarked() {
            Company company = company(CompanyFixture.create()
                    .withRedFlags(new RedFlag("200 layoffs", "https://news.example.com", YearMonth.of(2026, 3))));

            Vacancy rated = rate(company);

            assertThat(rated.evaluation().findRating())
                    .get()
                    .extracting(Rating::score, Rating::minus)
                    .containsExactly(new Score(5, 79), List.of());
        }

        @Test
        void submitRating_companyAppliedTo_flagsAlreadyApplied() {
            Company company = company(CompanyFixture.create());
            applications.insert(
                    ApplicationFixture.create().withCompanyId(company.id()).build());

            Vacancy rated = rate(company);

            VacancyAssert.assertThat(rated).evaluation().hasFlags("already_applied");
        }

        @Test
        void submitRating_companyAsksToWait_flagsReapplyWait() {
            Company company = company(CompanyFixture.create().withReapplyAfter(LocalDate.of(2027, 5, 1)));

            Vacancy rated = rate(company);

            VacancyAssert.assertThat(rated).evaluation().hasFlags("reapply_wait");
        }

        @Test
        void submitRating_rejection_storesFilteredByRatingStep() {
            String id = store(
                            vacancies,
                            VacancyFixture.create()
                                    .withText("Stack: Django, Rails, FastAPI.")
                                    .passed(1))
                    .id();
            Batch batch = batch(EvaluationStage.RATING, 10);

            service.submitRating(
                    batch.id(),
                    List.of(new RatingSubmission(id, new RatingRejection("role", "Stack: Django, Rails, FastAPI."))));

            VacancyAssert.assertThat(vacancies.get(id))
                    .hasStatus(VacancyStatus.FILTERED)
                    .evaluation()
                    .hasFilter(FilterResultFixture.rejectedAtRating("role", "Stack: Django, Rails, FastAPI."));
        }

        @Test
        void submitRating_rejectionQuoteNotFound_storesNone() {
            Company company = company(CompanyFixture.create());
            String rated = passed(company, LocalDate.of(2026, 11, 13));
            String rejected = passed(company, LocalDate.of(2026, 11, 12));
            Batch batch = batch(EvaluationStage.RATING, 10);

            assertThatThrownBy(() -> service.submitRating(
                            batch.id(),
                            List.of(
                                    new RatingSubmission(rated, LEAD_AND_JAVA),
                                    new RatingSubmission(rejected, new RatingRejection("role", "Python only")))))
                    .isInstanceOf(InvalidValueException.class)
                    .hasMessageStartingWith("Vacancy " + rejected + ": The quote is not in");
            VacancyAssert.assertThat(vacancies.get(rated)).hasStatus(VacancyStatus.PASSED);
        }

        @Test
        void submitRating_unknownPlus_throws() {
            String id = passed(company(CompanyFixture.create()), LocalDate.of(2026, 11, 13));
            Batch batch = batch(EvaluationStage.RATING, 10);
            RatingVerdict unknownPlus = new RatingVerdict(List.of(9), List.of(), List.of(), "Lead.");

            assertThatThrownBy(() -> service.submitRating(batch.id(), List.of(new RatingSubmission(id, unknownPlus))))
                    .isInstanceOf(InvalidValueException.class)
                    .hasMessage("Vacancy " + id + ": Unknown plus numbers: [9]");
        }
    }

    @Nested
    class Runs {

        @Test
        void nextBatch_firstBatch_opensRunOfStage() {
            fetched();

            batch(EvaluationStage.FILTER, 10);

            RunsAssert.assertThat(journal())
                    .singleElement()
                    .hasStage(RunStage.FILTER)
                    .hasSource(null)
                    .hasStatus(RunStatus.RUNNING)
                    .hasCounters(RunCounters.evaluation(1, 0, 0))
                    .extracting(Run::startedAt)
                    .isEqualTo(NOW);
        }

        @Test
        void nextBatch_secondBatch_countsIntoSameRun() {
            fetched(LocalDate.of(2026, 11, 13));
            fetched(LocalDate.of(2026, 11, 12));
            batch(EvaluationStage.FILTER, 1);

            batch(EvaluationStage.FILTER, 1);

            RunsAssert.assertThat(journal()).singleElement().hasCounters(RunCounters.evaluation(2, 0, 0));
        }

        @Test
        void nextBatch_model_recordsItInRun() {
            fetched();

            service.nextBatch(EvaluationStage.FILTER, 10, "claude-haiku-5-5");

            RunsAssert.assertThat(journal()).singleElement().hasModel("claude-haiku-5-5");
        }

        @Test
        void nextBatch_noModel_leavesRunWithout() {
            fetched();

            batch(EvaluationStage.FILTER, 10);

            RunsAssert.assertThat(journal()).singleElement().hasModel(null);
        }

        @Test
        void nextBatch_blankModel_throwsAndLeasesNothing() {
            String id = fetched();

            assertThatThrownBy(() -> service.nextBatch(EvaluationStage.FILTER, 10, " "))
                    .isInstanceOf(InvalidValueException.class);

            assertThat(vacancies.get(id).lease()).isNull();
        }

        @Test
        void nextBatch_nothingWaits_opensNoRun() {
            service.nextBatch(EvaluationStage.FILTER, 10, null);

            assertThat(journal()).isEmpty();
        }

        @Test
        void submitFilter_queueEmptied_endsRunOk() {
            String id = fetched();
            Batch batch = batch(EvaluationStage.FILTER, 10);

            service.submitFilter(batch.id(), List.of(pass(id)));

            RunsAssert.assertThat(journal())
                    .singleElement()
                    .hasStatus(RunStatus.OK)
                    .hasCounters(RunCounters.evaluation(1, 1, 0))
                    .hasFinishedAt(NOW);
        }

        @Test
        void submitFilter_pipelineReadAfterLastVerdict_countsIntoTheBuiltInRecord() {
            String id = fetched();
            EvaluationService builtIn = service(new PipelineReadAfterEachVerdict(vacancies, service), criteria);
            Batch batch = builtIn.nextBatch(
                            EvaluationStage.FILTER, 10, null, Set.of(), BuiltInTake.unbounded(BUILT_IN_RUN_ID))
                    .orElseThrow();

            builtIn.submitFilter(batch.id(), List.of(pass(id)), List.of(), Actor.BUILT_IN);

            RunsAssert.assertThat(journal())
                    .singleElement()
                    .hasBuiltInRunId(BUILT_IN_RUN_ID)
                    .hasCounters(RunCounters.evaluation(1, 1, 0))
                    .isOk();
        }

        @Test
        void submitFilter_agentWhileBuiltInRecordOpen_countsOnlyInAgentRecord() {
            fetched(LocalDate.of(2026, 11, 13));
            String agentsOwn = fetched(LocalDate.of(2026, 11, 12));
            service.nextBatch(EvaluationStage.FILTER, 1, null, Set.of(), BuiltInTake.unbounded(BUILT_IN_RUN_ID))
                    .orElseThrow();
            Batch batch = batch(EvaluationStage.FILTER, 1);

            service.submitFilter(batch.id(), List.of(pass(agentsOwn)));

            RunsAssert.assertThat(journal())
                    .satisfiesExactlyInAnyOrder(
                            builtIn -> RunAssert.assertThat(builtIn)
                                    .hasBuiltInRunId(BUILT_IN_RUN_ID)
                                    .hasCounters(RunCounters.evaluation(1, 0, 0)),
                            agent -> RunAssert.assertThat(agent)
                                    .hasBuiltInRunId(null)
                                    .hasCounters(RunCounters.evaluation(1, 1, 0)));
        }

        @Test
        void submitFilter_vacancyLeftQueueBeforeItsVerdictWasStored_takesItOutOfTheCount() {
            String id = fetched();
            Batch batch = batch(EvaluationStage.FILTER, 10);
            EvaluationService racing = service(new AnotherInstanceBlocksBeforeVerdict(vacancies, id), criteria);

            racing.submitFilter(batch.id(), List.of(pass(id)));

            RunsAssert.assertThat(journal()).singleElement().hasCounters(RunCounters.evaluation(1, 0, 0));
        }

        @Test
        void submitFilter_passedAndRejected_countsTheRejected() {
            String kept = fetched(LocalDate.of(2026, 11, 13));
            String dropped = fetched(LocalDate.of(2026, 11, 12));
            Batch batch = batch(EvaluationStage.FILTER, 10);

            service.submitFilter(batch.id(), List.of(pass(kept), reject(dropped)));

            RunsAssert.assertThat(journal()).singleElement().hasCounters(RunCounters.evaluation(2, 2, 1));
        }

        @Test
        void submitFilter_rejectionWithoutQuoteInText_countsAsPassed() {
            String id = fetched();
            Batch batch = batch(EvaluationStage.FILTER, 10);

            service.submitFilter(batch.id(), List.of(new FilterSubmission(id, VacancyFixture.ROLE, REJECT_UNQUOTED)));

            RunsAssert.assertThat(journal()).singleElement().hasCounters(RunCounters.evaluation(1, 1, 0));
        }

        @Test
        void submitRating_ratedAndRejected_countsTheRejected() {
            Company company = company(CompanyFixture.create());
            String rated = passed(company, LocalDate.of(2026, 11, 13));
            String rejected = passed(company, LocalDate.of(2026, 11, 12));
            Batch batch = batch(EvaluationStage.RATING, 10);

            service.submitRating(
                    batch.id(),
                    List.of(
                            new RatingSubmission(rated, LEAD_AND_JAVA),
                            new RatingSubmission(rejected, new RatingRejection("role", VacancyFixture.ROLE))));

            RunsAssert.assertThat(journal()).singleElement().hasCounters(RunCounters.evaluation(2, 2, 1));
        }

        @Test
        void submitFilter_rejectedVacancyLeftQueue_isNotCountedAsRejected() {
            String skipped = fetched(LocalDate.of(2026, 11, 13));
            String stored = fetched(LocalDate.of(2026, 11, 12));
            Batch batch = batch(EvaluationStage.FILTER, 10);
            EvaluationService racing = service(new AnotherInstanceBlocksBeforeVerdict(vacancies, skipped), criteria);

            racing.submitFilter(batch.id(), List.of(reject(skipped), reject(stored)));

            RunsAssert.assertThat(journal()).singleElement().hasCounters(RunCounters.evaluation(2, 1, 1));
        }

        @Test
        void submitFilter_anotherSubmissionCountsFirst_keepsBothCounts() {
            String own = fetched();
            Batch batch = batch(EvaluationStage.FILTER, 10);
            EvaluationService racing = service(vacancies, criteria, new AnotherSubmissionCountsFirst(runs));

            racing.submitFilter(batch.id(), List.of(reject(own)));

            RunsAssert.assertThat(journal()).singleElement().hasCounters(RunCounters.evaluation(1, 2, 2));
        }

        @Test
        void submitFilter_runOpenedBeforeRejectedWereCounted_leavesThemUncounted() {
            runs.insert(RunFixture.evaluation(RunStage.FILTER)
                    .startedAt(NOW)
                    .withCounters(RunCounters.evaluation(2, 2, null))
                    .build());
            String id = fetched();
            Batch batch = batch(EvaluationStage.FILTER, 10);

            service.submitFilter(batch.id(), List.of(reject(id)));

            RunsAssert.assertThat(journal()).singleElement().hasCounters(RunCounters.evaluation(3, 3, null));
        }

        @Test
        void recordRefusal_batchOut_writesItIntoTheOpenFilterRecord() {
            fetched(LocalDate.of(2026, 11, 13));
            fetched(LocalDate.of(2026, 11, 12));
            batch(EvaluationStage.FILTER, 1);

            service.recordRefusal(EvaluationStage.FILTER, "Vacancies not in the batch: [c1]");

            RunsAssert.assertThat(journal())
                    .singleElement()
                    .hasStage(RunStage.FILTER)
                    .hasStatus(RunStatus.RUNNING)
                    .hasErrors("Vacancies not in the batch: [c1]");
        }

        @Test
        void recordRefusal_noRecordRuns_opensOneWithIt() {
            service.recordRefusal(EvaluationStage.FILTER, "Batch 'gone' is unknown");

            RunsAssert.assertThat(journal())
                    .singleElement()
                    .hasStage(RunStage.FILTER)
                    .hasErrors("Batch 'gone' is unknown");
        }

        @Test
        void submitFilter_vacanciesStillWait_keepsRunRunning() {
            String first = fetched(LocalDate.of(2026, 11, 13));
            fetched(LocalDate.of(2026, 11, 12));
            Batch batch = batch(EvaluationStage.FILTER, 1);

            service.submitFilter(batch.id(), List.of(pass(first)));

            RunsAssert.assertThat(journal()).singleElement().hasStatus(RunStatus.RUNNING);
        }

        @Test
        void submitFilter_filterStage_leavesRatingWithoutRun() {
            String id = fetched();
            Batch batch = batch(EvaluationStage.FILTER, 10);

            service.submitFilter(batch.id(), List.of(pass(id)));

            assertThat(journal()).extracting(Run::stage).containsExactly(RunStage.FILTER);
        }

        @Test
        void nextBatch_lastLeaseRanOutWithVacanciesWaiting_failsRun() {
            fetched();
            batch(EvaluationStage.FILTER, 10);
            clock.advance(PAST_LEASE);

            service.nextBatch(EvaluationStage.FILTER, 10, null);

            RunsAssert.assertThat(journal()).last().hasFailedWith(StageJournal.LEASE_EXPIRED);
        }

        @Test
        void nextBatch_afterRunFailed_opensNewRun() {
            fetched();
            batch(EvaluationStage.FILTER, 10);
            clock.advance(PAST_LEASE);

            service.nextBatch(EvaluationStage.FILTER, 10, null);

            assertThat(journal()).extracting(Run::status).containsExactly(RunStatus.RUNNING, RunStatus.FAILED);
        }

        @Test
        void submitFilter_accepted_recordsLastSubmission() {
            String first = fetched(LocalDate.of(2026, 11, 13));
            fetched(LocalDate.of(2026, 11, 12));
            Batch batch = batch(EvaluationStage.FILTER, 1);
            clock.advance(Duration.ofMinutes(5));

            service.submitFilter(batch.id(), List.of(pass(first)));

            assertThat(journal())
                    .singleElement()
                    .extracting(Run::lastSubmittedAt)
                    .isEqualTo(NOW.plus(Duration.ofMinutes(5)));
        }

        @Test
        void activity_agentStoppedForLeaseTime_endsRunOk() {
            String first = fetched(LocalDate.of(2026, 11, 13));
            fetched(LocalDate.of(2026, 11, 12));
            service.submitFilter(batch(EvaluationStage.FILTER, 1).id(), List.of(pass(first)));
            clock.advance(EvaluationService.LEASE);

            service.activity();

            RunsAssert.assertThat(journal()).singleElement().isOk();
        }

        @Test
        void activity_agentStoppedShortly_keepsRunButNotRunning() {
            String first = fetched(LocalDate.of(2026, 11, 13));
            fetched(LocalDate.of(2026, 11, 12));
            service.submitFilter(batch(EvaluationStage.FILTER, 1).id(), List.of(pass(first)));
            clock.advance(Duration.ofMinutes(29));

            EvaluationActivity filter = service.activity().getFirst();

            assertThat(filter)
                    .extracting(
                            EvaluationActivity::running,
                            EvaluationActivity::waiting,
                            EvaluationActivity::lastSubmittedAt)
                    .containsExactly(false, 1, NOW);
            assertThat(filter.openRunId()).isNotNull();
        }

        @Test
        void activity_newRunWithoutSubmissions_keepsLastSubmissionOfRunBefore() {
            String first = fetched(LocalDate.of(2026, 11, 13));
            fetched(LocalDate.of(2026, 11, 12));
            service.submitFilter(batch(EvaluationStage.FILTER, 1).id(), List.of(pass(first)));
            clock.advance(EvaluationService.LEASE);
            service.activity();
            batch(EvaluationStage.FILTER, 1);

            EvaluationActivity filter = service.activity().getFirst();

            assertThat(journal()).extracting(Run::status).containsExactlyInAnyOrder(RunStatus.OK, RunStatus.RUNNING);
            assertThat(filter.lastSubmittedAt()).isEqualTo(NOW);
        }

        @Test
        void activity_batchOut_isRunningWithLeasedVacancies() {
            fetched(LocalDate.of(2026, 11, 13));
            fetched(LocalDate.of(2026, 11, 12));
            batch(EvaluationStage.FILTER, 1);

            List<EvaluationActivity> activity = service.activity();

            assertThat(activity)
                    .extracting(
                            EvaluationActivity::stage,
                            EvaluationActivity::running,
                            EvaluationActivity::waiting,
                            EvaluationActivity::leased)
                    .containsExactly(
                            tuple(EvaluationStage.FILTER, true, 2, 1), tuple(EvaluationStage.RATING, false, 0, 0));
        }

        @Test
        void activity_leaseRanOut_failsRunWithoutAnotherBatch() {
            fetched();
            batch(EvaluationStage.FILTER, 10);
            clock.advance(PAST_LEASE);

            EvaluationActivity filter = service.activity().getFirst();

            RunsAssert.assertThat(journal()).singleElement().hasStatus(RunStatus.FAILED);
            assertThat(filter)
                    .extracting(EvaluationActivity::running, EvaluationActivity::openRunId)
                    .containsExactly(false, null);
        }

        @Test
        void activity_watchedCompanyStillWaits_keepsRatingRunOpen() {
            Company watched = company(CompanyFixture.create().withWatch());
            Company other = company(CompanyFixture.create().withName("Other AG"));
            String rated = passed(other, LocalDate.of(2026, 11, 13));
            Batch batch = batch(EvaluationStage.RATING, 1);
            passed(watched, LocalDate.of(2026, 11, 12));
            service.submitRating(batch.id(), List.of(new RatingSubmission(rated, LEAD_AND_JAVA)));

            service.activity();

            RunsAssert.assertThat(journal())
                    .filteredOn(run -> run.stage() == RunStage.RATING)
                    .singleElement()
                    .hasStatus(RunStatus.RUNNING);
        }

        @Test
        void activity_noCriteria_isIdle() {
            fetched();
            EvaluationService withoutCriteria = service(vacancies, new FakeCriteriaRepository());

            assertThat(withoutCriteria.activity())
                    .extracting(EvaluationActivity::running, EvaluationActivity::waiting)
                    .containsExactly(tuple(false, 1), tuple(false, 0));
        }
    }

    private static final class AnotherInstanceLeasesFirst extends ForwardingVacancyRepository {

        private int lost;

        AnotherInstanceLeasesFirst(VacancyRepository delegate) {
            super(delegate);
        }

        @Override
        public Vacancy update(Vacancy vacancy) {
            if (vacancy.lease() == null || lost == LOST_TO_ANOTHER_INSTANCE) {
                return super.update(vacancy);
            }
            lost++;
            Vacancy taken = super.findById(Objects.requireNonNull(vacancy.id())).orElseThrow();
            taken.lease(new Lease("another-batch", VacancyStatus.FETCHED, 1, NOW.plus(PAST_LEASE)));
            super.update(taken);
            throw new ConcurrentUpdateException(StoreRefusal.VACANCY_CHANGED.with(String.valueOf(vacancy.id())));
        }
    }

    private static final class EveryVerdictWriteLost extends ForwardingVacancyRepository {

        EveryVerdictWriteLost(VacancyRepository delegate) {
            super(delegate);
        }

        @Override
        public Vacancy update(Vacancy vacancy) {
            throw new ConcurrentUpdateException(StoreRefusal.VACANCY_CHANGED.with(String.valueOf(vacancy.id())));
        }
    }

    private static final class AnotherInstanceBlocksBeforeVerdict extends ForwardingVacancyRepository {

        private final String id;
        private boolean blocked;

        AnotherInstanceBlocksBeforeVerdict(VacancyRepository delegate, String id) {
            super(delegate);
            this.id = id;
        }

        @Override
        public Vacancy update(Vacancy vacancy) {
            if (!blocked && id.equals(vacancy.id()) && vacancy.lease() == null) {
                blocked = true;
                Vacancy other = super.findById(id).orElseThrow();
                other.filterOutBlocked(NOW);
                super.update(other);
            }
            return super.update(vacancy);
        }
    }

    private static final class AnotherSubmissionCountsFirst extends ForwardingRunRepository {

        private boolean counted;

        AnotherSubmissionCountsFirst(RunRepository delegate) {
            super(delegate);
        }

        @Override
        public Run update(Run run) {
            if (!counted && run.counters().submitted() > 0) {
                counted = true;
                Run other = super.findById(Objects.requireNonNull(run.id())).orElseThrow();
                other.submitted(1, 1, NOW);
                super.update(other);
            }
            return super.update(run);
        }
    }

    private static final class PipelineReadAfterEachVerdict extends ForwardingVacancyRepository {

        private final EvaluationService pipeline;

        PipelineReadAfterEachVerdict(VacancyRepository delegate, EvaluationService pipeline) {
            super(delegate);
            this.pipeline = pipeline;
        }

        @Override
        public Vacancy update(Vacancy vacancy) {
            Vacancy stored = super.update(vacancy);
            if (stored.lease() == null && stored.status() != VacancyStatus.FETCHED) {
                pipeline.activity();
            }
            return stored;
        }
    }

    private static final class AnotherInstanceWritesFirst extends ForwardingVacancyRepository {

        private final String id;
        private boolean conflicted;

        AnotherInstanceWritesFirst(VacancyRepository delegate, String id) {
            super(delegate);
            this.id = id;
        }

        @Override
        public Vacancy update(Vacancy vacancy) {
            if (!conflicted && id.equals(vacancy.id())) {
                conflicted = true;
                super.update(super.findById(id).orElseThrow());
            }
            return super.update(vacancy);
        }
    }

    @Nested
    class Places {

        private static final int ROOM_OF_A_SPELLING = 300;

        private PlaceAlias waiting(String raw) {
            return places.insertAlias(
                    PlaceAliasFixture.create().unsaved().withRaw(raw).build());
        }

        private String fetchedWithHalfOfTheTextLimit(String city, LocalDate postedAt) {
            return store(
                            vacancies,
                            VacancyFixture.create()
                                    .withCity(city)
                                    .withText("x".repeat(EvaluationService.MAX_BATCH_TEXT / 2 - ROOM_OF_A_SPELLING / 2))
                                    .withPostedAt(postedAt)
                                    .fetched())
                    .id();
        }

        private void rejectedIn(String city) {
            store(vacancies, VacancyFixture.create().withCity(city).titleRejected("junior"));
        }

        private static List<String> keys(Batch batch) {
            return batch.places().spellings().stream()
                    .map(task -> task.spelling().key())
                    .toList();
        }

        @Test
        void nextBatch_filter_carriesWaitingSpellings() {
            waiting("Bern");
            String id = fetched();

            Batch batch = batch(EvaluationStage.FILTER, 10);

            assertThat(ids(batch)).containsExactly(id);
            assertThat(keys(batch)).containsExactly("bern");
        }

        @Test
        void nextBatch_candidatesTakeTheRoomOfAText_leavesTheVacancyForTheNextBatch() {
            sources.replace(SourceConfigFixture.create().withId("hhru").build());
            waiting("Киров");
            String first = fetchedWithHalfOfTheTextLimit("Киров", LocalDate.of(2026, 11, 13));
            fetchedWithHalfOfTheTextLimit("Киров", LocalDate.of(2026, 11, 12));

            Batch batch = batch(EvaluationStage.FILTER, 10);

            assertThat(keys(batch)).containsExactly("киров");
            assertThat(ids(batch)).containsExactly(first);
        }

        @Test
        void nextBatch_spellingWithoutCandidates_leavesTheRoomToTheTexts() {
            sources.replace(SourceConfigFixture.create().withId("hhru").build());
            waiting("Qwert");
            String first = fetchedWithHalfOfTheTextLimit("Qwert", LocalDate.of(2026, 11, 13));
            String second = fetchedWithHalfOfTheTextLimit("Qwert", LocalDate.of(2026, 11, 12));

            Batch batch = batch(EvaluationStage.FILTER, 10);

            assertThat(keys(batch)).containsExactly("qwert");
            assertThat(ids(batch)).containsExactly(first, second);
        }

        @Test
        void release_wholeBatch_freesItsSpellings() {
            waiting("Bern");
            fetched();
            Batch batch = batch(EvaluationStage.FILTER, 10);

            service.release(batch.id(), List.of());

            assertThat(places.findAlias("bern").orElseThrow().free(clock.instant()))
                    .isTrue();
        }

        @Test
        void release_namedVacancies_keepsSpellings() {
            waiting("Bern");
            String id = fetched();
            Batch batch = batch(EvaluationStage.FILTER, 10);

            service.release(batch.id(), List.of(id));

            assertThat(places.findAlias("bern").orElseThrow().leasedTo(batch.id(), clock.instant()))
                    .isTrue();
        }

        @Test
        void nextBatch_secondBatch_getsNoSpellingOfTheFirst() {
            waiting("Bern");
            fetched(LocalDate.of(2026, 11, 13));
            fetched(LocalDate.of(2026, 11, 12));
            batch(EvaluationStage.FILTER, 1);

            Batch second = batch(EvaluationStage.FILTER, 1);

            assertThat(second.places().spellings()).isEmpty();
        }

        @Test
        void nextBatch_noVacancyWaits_handsOutSpellingsAlone() {
            waiting("Zug");
            store(vacancies, VacancyFixture.create().withCity("Zug").passed(1));

            Batch batch = batch(EvaluationStage.FILTER, 10);

            assertThat(batch.vacancies()).isEmpty();
            assertThat(keys(batch)).containsExactly("zug");
            RunsAssert.assertThat(journal()).isEmpty();
        }

        @Test
        void nextBatch_spellingOfTitleRejectedVacanciesOnly_isEmpty() {
            waiting("Zug");
            rejectedIn("Zug");

            assertThat(service.nextBatch(EvaluationStage.FILTER, 10, null)).isEmpty();
        }

        @Test
        void nextBatch_spellingNotAnswered_isHandedOutAgainAfterTheLease() {
            waiting("Zug");
            store(vacancies, VacancyFixture.create().withCity("Zug").passed(1));
            batch(EvaluationStage.FILTER, 10);
            clock.advance(PAST_LEASE);

            Batch next = batch(EvaluationStage.FILTER, 10);

            assertThat(keys(next)).containsExactly("zug");
        }

        @Test
        void nextBatch_rating_carriesNoSpellings() {
            waiting("Bern");
            passed(company(CompanyFixture.create()), LocalDate.of(2026, 11, 13));

            Batch batch = batch(EvaluationStage.RATING, 10);

            assertThat(batch.places()).isEqualTo(SpellingBatch.NONE);
        }

        @Test
        void submitFilter_placesAlone_marksThem() {
            waiting("Zug");
            store(vacancies, VacancyFixture.create().withCity("Zug").passed(1));
            Batch batch = batch(EvaluationStage.FILTER, 10);

            Submitted submitted = service.submitFilter(
                    batch.id(), List.of(), List.of(new SpellingAnswer("zug", new PlaceAnswer.Unsure())));

            assertThat(submitted.places()).singleElement().isInstanceOf(SpellingOutcome.Marked.class);
            assertThat(places.getAlias("zug").state()).isEqualTo(new AliasState.Unsure());
        }

        @Test
        void submitFilter_placeAnswerAndRejectByCityInAllowedCountry_passesFlagged() {
            criteria.insert(criteria.findActive()
                    .orElseThrow()
                    .next(CriteriaFixture.create().withCountryRule("CH").build(), NOW));
            waiting("Köniz");
            String id = store(
                            vacancies, VacancyFixture.create().withCity("Köniz").fetched())
                    .id();
            Batch batch = batch(EvaluationStage.FILTER, 10);
            FilterVerdict rejectByCity =
                    new FilterVerdict(Verdict.REJECT, List.of(FilterResultFixture.rule("country", "Köniz")), List.of());

            service.submitFilter(
                    batch.id(),
                    List.of(new FilterSubmission(id, VacancyFixture.ROLE, rejectByCity)),
                    List.of(new SpellingAnswer(
                            "koniz",
                            new PlaceAnswer.Located(List.of(List.of(
                                    PlaceStep.country("CH"),
                                    PlaceStep.region("CH-BE", "Bern"),
                                    PlaceStep.city("Köniz")))))));

            VacancyAssert.assertThat(vacancies.get(id))
                    .hasStatus(VacancyStatus.PASSED)
                    .evaluation()
                    .hasFlags("place_in_allowed_country");
        }

        @Test
        void nextBatch_spellingThatGetsNoPlace_isNoQuestionToTheAgent() {
            places.insertAlias(PlaceAliasFixture.create()
                    .unsaved()
                    .withRaw("Opportunity")
                    .noPlace()
                    .build());
            store(vacancies, VacancyFixture.create().withCity("Opportunity").fetched());

            Batch batch = batch(EvaluationStage.FILTER, 10);

            assertThat(batch.vacancies()).hasSize(1);
            assertThat(batch.places()).isEqualTo(SpellingBatch.NONE);
        }

        @Test
        void submitFilter_userDecidedWhileTheBatchHeldTheSpelling_keepsTheDecisionAndPassesTheRejectByCity() {
            criteria.insert(criteria.findActive()
                    .orElseThrow()
                    .next(CriteriaFixture.create().withCountryRule("CH").build(), NOW));
            waiting("Opportunity");
            String id = store(
                            vacancies,
                            VacancyFixture.create().withCity("Opportunity").fetched())
                    .id();
            Batch batch = batch(EvaluationStage.FILTER, 10);
            places.updateAlias(places.getAlias("opportunity").marked(new AliasState.NoPlace(), Actor.USER, NOW));
            FilterVerdict rejectByCity = new FilterVerdict(
                    Verdict.REJECT, List.of(FilterResultFixture.rule("country", "Opportunity")), List.of());

            Submitted submitted = service.submitFilter(
                    batch.id(),
                    List.of(new FilterSubmission(id, VacancyFixture.ROLE, rejectByCity)),
                    List.of(new SpellingAnswer(
                            "opportunity", new PlaceAnswer.Located(List.of(List.of(PlaceStep.country("DE")))))));

            assertThat(submitted.places()).containsExactly(new SpellingOutcome.NotHeld("opportunity"));
            assertThat(places.getAlias("opportunity").state()).isEqualTo(new AliasState.NoPlace());
            VacancyAssert.assertThat(vacancies.get(id))
                    .hasStatus(VacancyStatus.PASSED)
                    .hasPlaces()
                    .evaluation()
                    .hasFlags("quote_not_found");
        }

        @Test
        void submitFilter_verdictsAndWrongPlace_storesTheVerdicts() {
            waiting("Bern");
            String id = fetched();
            Batch batch = batch(EvaluationStage.FILTER, 10);

            Submitted submitted = service.submitFilter(
                    batch.id(),
                    List.of(pass(id)),
                    List.of(new SpellingAnswer(
                            "bern", new PlaceAnswer.Located(List.of(List.of(PlaceStep.country("XX")))))));

            assertThat(submitted.places())
                    .containsExactly(new SpellingOutcome.Refused("bern", "Not an ISO 3166 country code: XX"));
            VacancyAssert.assertThat(vacancies.get(id)).hasStatus(VacancyStatus.PASSED);
        }

        @Test
        void submitFilter_lastVerdictWithPlaceUnanswered_freesAndNamesIt() {
            waiting("Bern");
            String id = fetched();
            Batch batch = batch(EvaluationStage.FILTER, 10);

            Submitted submitted = service.submitFilter(batch.id(), List.of(pass(id)));

            assertThat(submitted.unanswered()).containsExactly("bern");
            assertThat(keys(batch(EvaluationStage.FILTER, 10))).containsExactly("bern");
        }

        @Test
        void submitFilter_lastVerdictWithPlaceAnswerRefused_keepsItHeld() {
            waiting("Bern");
            String id = fetched();
            Batch batch = batch(EvaluationStage.FILTER, 10);

            Submitted submitted = service.submitFilter(
                    batch.id(),
                    List.of(pass(id)),
                    List.of(new SpellingAnswer(
                            "bern", new PlaceAnswer.Located(List.of(List.of(PlaceStep.country("XX")))))));

            assertThat(submitted.unanswered()).isEmpty();
            assertThat(places.getAlias("bern").leasedTo(batch.id(), clock.instant()))
                    .isTrue();
        }

        @Test
        void submitFilter_lastVerdictWithPlaceRefusedBeforeTheCall_keepsItHeld() {
            waiting("Bern");
            String first = fetched(LocalDate.of(2026, 11, 13));
            fetched(LocalDate.of(2026, 11, 12));
            Batch batch = batch(EvaluationStage.FILTER, 1);

            Submitted submitted = service.submitFilter(batch.id(), List.of(pass(first)), List.of(), Set.of("bern"));

            assertThat(submitted.unanswered()).isEmpty();
            assertThat(keys(batch(EvaluationStage.FILTER, 10))).isEmpty();
        }

        @Test
        void submitFilter_verdictsStillPending_keepsPlacesHeld() {
            waiting("Bern");
            String first = fetched(LocalDate.of(2026, 11, 13));
            fetched(LocalDate.of(2026, 11, 12));
            Batch batch = batch(EvaluationStage.FILTER, 10);

            Submitted submitted = service.submitFilter(batch.id(), List.of(pass(first)));

            assertThat(submitted.unanswered()).isEmpty();
            assertThat(places.getAlias("bern").leasedTo(batch.id(), clock.instant()))
                    .isTrue();
        }

        @Test
        void submitFilter_placesAloneLeavingOneUnanswered_freesAndNamesIt() {
            waiting("Zug");
            waiting("Bern");
            store(vacancies, VacancyFixture.create().withCity("Zug").passed(1));
            store(vacancies, VacancyFixture.create().withCity("Bern").passed(1));
            Batch batch = batch(EvaluationStage.FILTER, 10);

            Submitted submitted = service.submitFilter(
                    batch.id(), List.of(), List.of(new SpellingAnswer("zug", new PlaceAnswer.Unsure())));

            assertThat(submitted.unanswered()).containsExactly("bern");
            assertThat(places.getAlias("bern").free(clock.instant())).isTrue();
        }

        @Test
        void submitFilter_placesAloneOfUnknownBatch_throws() {
            assertThatThrownBy(() -> service.submitFilter(
                            "unknown", List.of(), List.of(new SpellingAnswer("zug", new PlaceAnswer.Unsure()))))
                    .isInstanceOf(UnknownBatchException.class);
        }

        @Test
        void submitFilter_neitherVerdictsNorPlaces_throws() {
            fetched();
            Batch batch = batch(EvaluationStage.FILTER, 10);

            assertThatThrownBy(() -> service.submitFilter(batch.id(), List.of(), List.of()))
                    .isInstanceOf(InvalidValueException.class);
        }
    }

    @Nested
    class VerdictsRefusedBesidePlaces {

        private static final PlaceAnswer.Located COUNTRY_THAT_IS_NONE =
                new PlaceAnswer.Located(List.of(List.of(PlaceStep.country("XX"))));
        private static final List<SpellingAnswer> ONE_STORED_ONE_REFUSED = List.of(
                new SpellingAnswer("bern", new PlaceAnswer.Unsure()), new SpellingAnswer("zug", COUNTRY_THAT_IS_NONE));
        private static final SpellingOutcome ZUG_REFUSED =
                new SpellingOutcome.Refused("zug", "Not an ISO 3166 country code: XX");

        private String id;
        private Batch batch;

        @BeforeEach
        void batchWithTwoSpellings() {
            places.insertAlias(
                    PlaceAliasFixture.create().unsaved().withRaw("Bern").build());
            places.insertAlias(
                    PlaceAliasFixture.create().unsaved().withRaw("Zug").build());
            id = fetched();
            store(vacancies, VacancyFixture.create().withCity("Zug").passed(1));
            batch = batch(EvaluationStage.FILTER, 10);
        }

        static Stream<Arguments> refusedVerdicts() {
            return Stream.of(
                    Arguments.argumentSet("repeated vacancy", verdicts(id -> List.of(pass(id), pass(id)))),
                    Arguments.argumentSet("vacancy not of the batch", verdicts(id -> List.of(pass("elsewhere")))),
                    Arguments.argumentSet(
                            "wrong role", verdicts(id -> List.of(new FilterSubmission(id, "Baker", PASS)))),
                    Arguments.argumentSet(
                            "rule the criteria do not have",
                            verdicts(id ->
                                    List.of(new FilterSubmission(id, VacancyFixture.ROLE, REJECT_UNKNOWN_RULE)))));
        }

        private static Function<String, List<FilterSubmission>> verdicts(
                Function<String, List<FilterSubmission>> verdicts) {
            return verdicts;
        }

        @ParameterizedTest
        @MethodSource("refusedVerdicts")
        void submitFilter_refusedVerdicts_tellsTheStoredAndTheRefusedPlace(
                Function<String, List<FilterSubmission>> verdicts) {
            VerdictsRefusedException refusal = refusalOf(verdicts.apply(id));

            assertThat(refusal.noneStored()).isTrue();
            assertThat(refusal.batchDropped()).isFalse();
            assertThat(refusal.places()).first().isInstanceOf(SpellingOutcome.Marked.class);
            assertThat(refusal.places()).last().isEqualTo(ZUG_REFUSED);
            assertThat(places.getAlias("bern").state()).isEqualTo(new AliasState.Unsure());
            VacancyAssert.assertThat(vacancies.get(id)).hasStatus(VacancyStatus.FETCHED);
        }

        @Test
        void submitFilter_vacancyNotOfTheBatch_claimsNotThatNothingWasStored() {
            VerdictsRefusedException refusal = refusalOf(List.of(pass("elsewhere")));

            assertThat(refusal)
                    .hasMessage("Vacancies not in the batch or already submitted: [elsewhere]."
                            + " The batch still waits for: [" + id + "]");
        }

        @Test
        void submitFilter_criteriaChanged_tellsThePlacesAndKeepsTheRefusedOneWithTheBatch() {
            criteria.insert(criteria.findActive()
                    .orElseThrow()
                    .next(CriteriaFixture.create().build(), NOW));

            VerdictsRefusedException refusal = refusalOf(List.of(pass(id)));

            assertThat(refusal).hasCauseInstanceOf(CriteriaChangedException.class);
            assertThat(refusal.batchDropped()).isTrue();
            assertThat(refusal.places()).last().isEqualTo(ZUG_REFUSED);
            assertThat(service.submitFilter(
                                    batch.id(), List.of(), List.of(new SpellingAnswer("zug", new PlaceAnswer.Unsure())))
                            .places())
                    .singleElement()
                    .isInstanceOf(SpellingOutcome.Marked.class);
        }

        @Test
        void submitFilter_vacanciesOfTheBatchGone_tellsThePlaces() {
            service.release(batch.id(), List.of(id));

            VerdictsRefusedException refusal = refusalOf(List.of(pass(id)));

            assertThat(refusal).hasCauseInstanceOf(UnknownBatchException.class);
            assertThat(refusal.batchDropped()).isTrue();
            assertThat(refusal.places()).last().isEqualTo(ZUG_REFUSED);
        }

        @Test
        void submitFilter_writeLostWhileStoring_saysNotThatNoVerdictWasStored() {
            EvaluationService losing = service(new EveryVerdictWriteLost(vacancies), criteria);

            assertThatThrownBy(() -> losing.submitFilter(batch.id(), List.of(pass(id)), ONE_STORED_ONE_REFUSED))
                    .isInstanceOfSatisfying(VerdictsRefusedException.class, refusal -> {
                        assertThat(refusal).hasCauseInstanceOf(ConcurrentUpdateException.class);
                        assertThat(refusal.noneStored()).isFalse();
                        assertThat(refusal.places()).last().isEqualTo(ZUG_REFUSED);
                    });
        }

        @Test
        void submitFilter_correctedVerdictsAfterARefusal_areAcceptedWithTheRefusedPlace() {
            refusalOf(List.of(pass("elsewhere")));

            Submitted submitted = service.submitFilter(
                    batch.id(), List.of(pass(id)), List.of(new SpellingAnswer("zug", new PlaceAnswer.Unsure())));

            assertThat(submitted.places()).singleElement().isInstanceOf(SpellingOutcome.Marked.class);
            VacancyAssert.assertThat(vacancies.get(id)).hasStatus(VacancyStatus.PASSED);
        }

        @Test
        void submitFilter_correctedVerdictsAloneAfterARefusal_areAccepted() {
            refusalOf(List.of(pass("elsewhere")));

            Submitted submitted = service.submitFilter(batch.id(), List.of(pass(id)));

            assertThat(submitted.unanswered()).containsExactly("zug");
            VacancyAssert.assertThat(vacancies.get(id)).hasStatus(VacancyStatus.PASSED);
        }

        @Test
        void submitFilter_storedPlaceSentAgain_saysThatItIsStored() {
            refusalOf(List.of(pass("elsewhere")));

            Submitted submitted = service.submitFilter(batch.id(), List.of(pass(id)), ONE_STORED_ONE_REFUSED);

            assertThat(submitted.places()).first().isEqualTo(new SpellingOutcome.AlreadyAnswered("bern"));
        }

        @Test
        void submitFilter_refusedVerdictsOfTheBuiltInRun_throwsThePlainRefusal() {
            assertThatThrownBy(() -> service.submitFilter(
                            batch.id(), List.of(pass("elsewhere")), List.of(), Set.of("zug"), Actor.BUILT_IN))
                    .isInstanceOf(InvalidValueException.class);
        }

        private VerdictsRefusedException refusalOf(List<FilterSubmission> verdicts) {
            return catchThrowableOfType(
                    VerdictsRefusedException.class,
                    () -> service.submitFilter(batch.id(), verdicts, ONE_STORED_ONE_REFUSED));
        }
    }

    @Nested
    class Release {

        @Test
        void release_named_putsOnlyThemBack() {
            String kept = fetched(LocalDate.of(2026, 11, 14));
            String released = fetched(LocalDate.of(2026, 11, 13));
            Batch batch = batch(EvaluationStage.FILTER, 10);

            int count = service.release(batch.id(), List.of(released));

            assertThat(count).isEqualTo(1);
            assertThat(vacancies.get(released).lease()).isNull();
            assertThat(vacancies.get(kept).leasedTo(batch.id())).isTrue();
        }

        @Test
        void release_none_putsBackEveryUnsubmitted() {
            String submitted = fetched(LocalDate.of(2026, 11, 14));
            String waiting = fetched(LocalDate.of(2026, 11, 13));
            Batch batch = batch(EvaluationStage.FILTER, 10);
            service.submitFilter(batch.id(), List.of(pass(submitted)));

            int count = service.release(batch.id(), List.of());

            assertThat(count).isEqualTo(1);
            VacancyAssert.assertThat(vacancies.get(submitted)).hasStatus(VacancyStatus.PASSED);
            assertThat(vacancies.get(waiting).lease()).isNull();
        }

        @Test
        void release_released_isHandedOutAgain() {
            String id = fetched();
            Batch batch = batch(EvaluationStage.FILTER, 10);
            service.release(batch.id(), List.of());

            assertThat(ids(batch(EvaluationStage.FILTER, 10))).containsExactly(id);
        }

        @Test
        void release_unknownBatch_putsNothingBack() {
            String id = fetched();
            Batch batch = batch(EvaluationStage.FILTER, 10);

            assertThat(service.release("another-batch", List.of())).isZero();
            assertThat(vacancies.get(id).leasedTo(batch.id())).isTrue();
        }
    }

    @Nested
    class Exclude {

        @Test
        void nextBatch_exclude_passesThemOver() {
            String excluded = fetched(LocalDate.of(2026, 11, 14));
            String taken = fetched(LocalDate.of(2026, 11, 13));

            Batch batch = service.nextBatch(EvaluationStage.FILTER, 10, null, Set.of(excluded))
                    .orElseThrow();

            assertThat(ids(batch)).containsExactly(taken);
            assertThat(vacancies.get(excluded).lease()).isNull();
        }

        @Test
        void nextBatch_excludeFillsWindow_takesThoseBehind() {
            String first = fetched(LocalDate.of(2026, 11, 14));
            String second = fetched(LocalDate.of(2026, 11, 13));
            String behind = fetched(LocalDate.of(2026, 11, 12));

            Batch batch = service.nextBatch(EvaluationStage.FILTER, 1, null, Set.of(first, second))
                    .orElseThrow();

            assertThat(ids(batch)).containsExactly(behind);
        }

        @Test
        void nextBatch_everyWaitingExcluded_isEmpty() {
            String only = fetched();

            assertThat(service.nextBatch(EvaluationStage.FILTER, 10, null, Set.of(only)))
                    .isEmpty();
        }
    }
}
