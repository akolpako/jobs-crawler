package io.github.akolpako.jobscrawler.adapter.out.mongo;

import static io.github.akolpako.jobscrawler.application.fake.StoredVacancies.store;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import io.github.akolpako.jobscrawler.adapter.out.mongo.lock.MongoCollectLock;
import io.github.akolpako.jobscrawler.adapter.out.mongo.lock.MongoEvaluateLock;
import io.github.akolpako.jobscrawler.adapter.out.mongo.lock.ShedLocks;
import io.github.akolpako.jobscrawler.adapter.out.mongo.repository.MongoApplicationRepository;
import io.github.akolpako.jobscrawler.adapter.out.mongo.repository.MongoCompanyLogoStore;
import io.github.akolpako.jobscrawler.adapter.out.mongo.repository.MongoCompanyRepository;
import io.github.akolpako.jobscrawler.adapter.out.mongo.repository.MongoCriteriaRepository;
import io.github.akolpako.jobscrawler.adapter.out.mongo.repository.MongoDuplicateDecisionRepository;
import io.github.akolpako.jobscrawler.adapter.out.mongo.repository.MongoLimitResets;
import io.github.akolpako.jobscrawler.adapter.out.mongo.repository.MongoModelCallJournal;
import io.github.akolpako.jobscrawler.adapter.out.mongo.repository.MongoModelKeyRepository;
import io.github.akolpako.jobscrawler.adapter.out.mongo.repository.MongoModelSettingsRepository;
import io.github.akolpako.jobscrawler.adapter.out.mongo.repository.MongoPlaceRepository;
import io.github.akolpako.jobscrawler.adapter.out.mongo.repository.MongoRefusalResets;
import io.github.akolpako.jobscrawler.adapter.out.mongo.repository.MongoRequestBudget;
import io.github.akolpako.jobscrawler.adapter.out.mongo.repository.MongoRunRepository;
import io.github.akolpako.jobscrawler.adapter.out.mongo.repository.MongoSettingsRepository;
import io.github.akolpako.jobscrawler.adapter.out.mongo.repository.MongoSourceConfigRepository;
import io.github.akolpako.jobscrawler.adapter.out.mongo.repository.MongoVacancyRepository;
import io.github.akolpako.jobscrawler.adapter.out.mongo.schema.MongoSchemaStore;
import io.github.akolpako.jobscrawler.adapter.out.mongo.secret.SecretCipher;
import io.github.akolpako.jobscrawler.application.collect.CardScreeningParts;
import io.github.akolpako.jobscrawler.application.collect.CollectJournal;
import io.github.akolpako.jobscrawler.application.collect.CollectPreparation;
import io.github.akolpako.jobscrawler.application.collect.CollectService;
import io.github.akolpako.jobscrawler.application.collect.CollectStores;
import io.github.akolpako.jobscrawler.application.collect.LaunchRuns;
import io.github.akolpako.jobscrawler.application.collect.Registries;
import io.github.akolpako.jobscrawler.application.collect.SourceAdapters;
import io.github.akolpako.jobscrawler.application.collect.SourceCollections;
import io.github.akolpako.jobscrawler.application.collect.SourcePacing;
import io.github.akolpako.jobscrawler.application.collect.SourceSelection;
import io.github.akolpako.jobscrawler.application.collect.SourceUsage;
import io.github.akolpako.jobscrawler.application.company.CompanyFacts;
import io.github.akolpako.jobscrawler.application.company.CompanyLogoService;
import io.github.akolpako.jobscrawler.application.company.CompanyRegistry;
import io.github.akolpako.jobscrawler.application.company.CompanyService;
import io.github.akolpako.jobscrawler.application.company.CompanyStores;
import io.github.akolpako.jobscrawler.application.company.LogoStores;
import io.github.akolpako.jobscrawler.application.company.TakenNames;
import io.github.akolpako.jobscrawler.application.config.ConfigStores;
import io.github.akolpako.jobscrawler.application.config.PresetService;
import io.github.akolpako.jobscrawler.application.config.SchemaMigrationService;
import io.github.akolpako.jobscrawler.application.config.SchemaStep;
import io.github.akolpako.jobscrawler.application.config.SourceLimitsReset;
import io.github.akolpako.jobscrawler.application.duplicate.DuplicateChecks;
import io.github.akolpako.jobscrawler.application.evaluation.BuiltInEvaluationService;
import io.github.akolpako.jobscrawler.application.evaluation.BuiltInJournal;
import io.github.akolpako.jobscrawler.application.evaluation.BuiltInSteps;
import io.github.akolpako.jobscrawler.application.evaluation.EvaluationGuides;
import io.github.akolpako.jobscrawler.application.evaluation.EvaluationService;
import io.github.akolpako.jobscrawler.application.evaluation.EvaluationStores;
import io.github.akolpako.jobscrawler.application.evaluation.StepSaving;
import io.github.akolpako.jobscrawler.application.evaluation.StepStores;
import io.github.akolpako.jobscrawler.application.evaluation.WaitingWork;
import io.github.akolpako.jobscrawler.application.fake.FakeEvaluationModel;
import io.github.akolpako.jobscrawler.application.fake.FakeHomePageReader;
import io.github.akolpako.jobscrawler.application.fake.FakeLogoDownloader;
import io.github.akolpako.jobscrawler.application.fake.FakeModelCatalog;
import io.github.akolpako.jobscrawler.application.fake.FakeModelTables;
import io.github.akolpako.jobscrawler.application.fake.FakeTownRepository;
import io.github.akolpako.jobscrawler.application.fake.FakeVacancySource;
import io.github.akolpako.jobscrawler.application.fake.QueuedExecutor;
import io.github.akolpako.jobscrawler.application.model.ModelAccess;
import io.github.akolpako.jobscrawler.application.model.ModelKeyService;
import io.github.akolpako.jobscrawler.application.model.ModelSettingsService;
import io.github.akolpako.jobscrawler.application.model.UnknownModelsLine;
import io.github.akolpako.jobscrawler.application.place.CityPlacesService;
import io.github.akolpako.jobscrawler.application.place.PlaceLocator;
import io.github.akolpako.jobscrawler.application.place.PlaceStores;
import io.github.akolpako.jobscrawler.application.place.SourceCountries;
import io.github.akolpako.jobscrawler.application.place.SpellingQueue;
import io.github.akolpako.jobscrawler.application.place.SpellingRecognition;
import io.github.akolpako.jobscrawler.application.port.in.collect.CollectCommand;
import io.github.akolpako.jobscrawler.application.port.in.collect.CollectionInProgressException;
import io.github.akolpako.jobscrawler.application.port.in.config.PresetLoad;
import io.github.akolpako.jobscrawler.application.port.in.config.SourceOverview;
import io.github.akolpako.jobscrawler.application.port.in.evaluation.Batch;
import io.github.akolpako.jobscrawler.application.port.in.evaluation.EvaluationRunningException;
import io.github.akolpako.jobscrawler.application.port.in.evaluation.EvaluationStage;
import io.github.akolpako.jobscrawler.application.port.in.evaluation.FilterSubmission;
import io.github.akolpako.jobscrawler.application.port.in.evaluation.Submitted;
import io.github.akolpako.jobscrawler.application.port.out.config.ConfigArchive;
import io.github.akolpako.jobscrawler.application.shared.PipelineClock;
import io.github.akolpako.jobscrawler.application.vacancy.TranslationService;
import io.github.akolpako.jobscrawler.domain.assertion.RunAssert;
import io.github.akolpako.jobscrawler.domain.company.Company;
import io.github.akolpako.jobscrawler.domain.evaluation.FilterResult.Verdict;
import io.github.akolpako.jobscrawler.domain.evaluation.FilterVerdict;
import io.github.akolpako.jobscrawler.domain.fixture.CompanyFixture;
import io.github.akolpako.jobscrawler.domain.fixture.CriteriaFixture;
import io.github.akolpako.jobscrawler.domain.fixture.ModelKeyFixture;
import io.github.akolpako.jobscrawler.domain.fixture.ModelTableFixture;
import io.github.akolpako.jobscrawler.domain.fixture.PlaceAliasFixture;
import io.github.akolpako.jobscrawler.domain.fixture.RunFixture;
import io.github.akolpako.jobscrawler.domain.fixture.SettingsFixture;
import io.github.akolpako.jobscrawler.domain.fixture.SourceConfigFixture;
import io.github.akolpako.jobscrawler.domain.fixture.VacancyFixture;
import io.github.akolpako.jobscrawler.domain.model.PreferenceTables;
import io.github.akolpako.jobscrawler.domain.model.ProviderKind;
import io.github.akolpako.jobscrawler.domain.place.AliasState;
import io.github.akolpako.jobscrawler.domain.place.Place;
import io.github.akolpako.jobscrawler.domain.run.Run;
import io.github.akolpako.jobscrawler.domain.run.RunMark;
import io.github.akolpako.jobscrawler.domain.run.RunStatus;
import io.github.akolpako.jobscrawler.domain.vacancy.StatusChange;
import io.github.akolpako.jobscrawler.domain.vacancy.Vacancy;
import io.github.akolpako.jobscrawler.domain.vacancy.VacancyStatus;
import java.nio.file.Path;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.Callable;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.stream.IntStream;
import java.util.stream.Stream;
import org.assertj.core.api.InstanceOfAssertFactories;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.RepeatedTest;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.mongodb.MongoDatabaseFactory;
import org.springframework.data.mongodb.core.MongoOperations;

@MongoSliceTest
class TwoInstancesTest {

    private static final FilterVerdict PASS = new FilterVerdict(Verdict.PASS, List.of(), List.of());

    @Autowired
    private MongoOperations mongo;

    @Autowired
    private MongoDatabaseFactory databases;

    @Autowired
    private SecretCipher cipher;

    private Instance first;
    private Instance second;
    private final ExecutorService threads = Executors.newFixedThreadPool(2);
    private final List<Integer> stepsRun = new CopyOnWriteArrayList<>();
    private final CountDownLatch otherInstanceWaits = new CountDownLatch(1);
    private final CountDownLatch lastStepRun = new CountDownLatch(1);

    @BeforeEach
    void startInstances() {
        first = new Instance();
        second = new Instance();
        first.criteria.insert(CriteriaFixture.create().firstVersion(Instant.now()));
        first.settings.save(SettingsFixture.create().build());
        first.sources.save(
                SourceConfigFixture.create().withId("jobsch").withPauseMs(0).build());
        first.sources.save(SourceConfigFixture.create()
                .withId("swissdevjobs")
                .withPauseMs(0)
                .build());
    }

    @AfterEach
    void stopInstances() {
        threads.close();
        first.locks.destroy();
        second.locks.destroy();
    }

    private <T> List<T> together(Callable<T> onFirst, Callable<T> onSecond) throws Exception {
        CyclicBarrier start = new CyclicBarrier(2);
        List<Future<T>> results = threads.invokeAll(List.of(
                () -> {
                    start.await();
                    return onFirst.call();
                },
                () -> {
                    start.await();
                    return onSecond.call();
                }));
        List<T> values = new ArrayList<>();
        for (Future<T> result : results) {
            values.add(result.get());
        }
        return values;
    }

    private int step(int number) {
        stepsRun.add(number);
        return 0;
    }

    private int lastStep(int number) {
        int changed = step(number);
        lastStepRun.countDown();
        return changed;
    }

    private void waitForLastStep(Duration poll) throws InterruptedException {
        otherInstanceWaits.countDown();
        lastStepRun.await(10, TimeUnit.SECONDS);
    }

    private int stepWaitingForOtherInstance(int number) {
        try {
            otherInstanceWaits.await(10, TimeUnit.SECONDS);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException(e);
        }
        return step(number);
    }

    private String fetched(Company company) {
        return store(
                        first.vacancies,
                        VacancyFixture.create()
                                .withCompany(company.id(), company.name())
                                .fetched())
                .id();
    }

    @Test
    void nextBatch_bothAtOnce_neverHandOutOneVacancyTwice() throws Exception {
        Company company = first.companies.insert(Company.named("Example AG"));
        IntStream.range(0, 30).forEach(i -> fetched(company));

        List<List<String>> taken =
                together(first::takeFilterBatchesOfFiveUntilNoneLeft, second::takeFilterBatchesOfFiveUntilNoneLeft);

        List<String> all = taken.stream().flatMap(List::stream).toList();
        assertThat(all).hasSize(30).doesNotHaveDuplicates();
    }

    @Test
    void submitFilter_batchTakenOnOther_isAccepted() {
        String id = fetched(first.companies.insert(Company.named("Example AG")));
        Batch batch =
                first.evaluation.nextBatch(EvaluationStage.FILTER, 10, null).orElseThrow();

        Submitted submitted = second.evaluation.submitFilter(
                batch.id(), List.of(new FilterSubmission(id, VacancyFixture.ROLE, PASS)));

        assertThat(submitted.accepted())
                .extracting(Vacancy::id, Vacancy::status)
                .containsExactly(org.assertj.core.groups.Tuple.tuple(id, VacancyStatus.PASSED));
    }

    @RepeatedTest(10)
    void blockAndVerdictAtOnce_loseNeitherChange() throws Exception {
        Company company = first.companies.insert(Company.named("Example AG"));
        String id = fetched(company);
        Batch batch =
                first.evaluation.nextBatch(EvaluationStage.FILTER, 10, null).orElseThrow();
        Company blocked = CompanyFixture.create()
                .withId(company.id())
                .withName(company.name())
                .withVersion(company.version())
                .withBlocked("Consulting only")
                .build();

        List<Object> results = together(
                () -> second.companyService.update(blocked),
                () -> first.evaluation.submitFilter(
                        batch.id(), List.of(new FilterSubmission(id, VacancyFixture.ROLE, PASS))));

        Vacancy stored = first.vacancies.findById(id).orElseThrow();
        boolean verdictStored = !((Submitted) results.get(1)).accepted().isEmpty();
        assertThat(stored.companyBlocked()).isTrue();
        assertThat(stored.history())
                .extracting(StatusChange::to)
                .contains(VacancyStatus.FILTERED)
                .matches(statuses -> statuses.contains(VacancyStatus.PASSED) == verdictStored);
    }

    @RepeatedTest(5)
    void recognizeWaiting_bothAtOnce_makeOnePlace() throws Exception {
        first.sources.save(SourceConfigFixture.create().withId("hhru").build());
        Stream.of("Москва", "Moscow", "Санкт-Петербург")
                .forEach(raw -> first.places.insertAlias(
                        PlaceAliasFixture.create().unsaved().withRaw(raw).build()));

        together(first::recognizeSpellings, second::recognizeSpellings);

        assertThat(first.places.findAll())
                .extracting(Place::name)
                .containsExactlyInAnyOrder("Russia", "Moscow", "Moscow", "Saint Petersburg", "Saint Petersburg");
        assertThat(first.places.findAliasesByKind(Set.of(AliasState.AliasKind.RESOLVED)))
                .hasSize(3);
    }

    @Test
    void start_bothCollectDifferentSources_oneIsRefused() {
        QueuedExecutor queued = new QueuedExecutor();
        List<String> running = first.collect(queued).start(new CollectCommand("jobsch", false));

        assertThatThrownBy(() -> second.collect(queued).start(new CollectCommand("swissdevjobs", false)))
                .isInstanceOfSatisfying(
                        CollectionInProgressException.class,
                        e -> assertThat(e.runIds()).isEqualTo(running));
    }

    @Test
    void startBuiltIn_otherInstanceRuns_isRefusedWithItsRun() {
        fetched(first.companies.insert(Company.named("Example AG")));
        new MongoModelKeyRepository(mongo, cipher).save(ModelKeyFixture.create().build());
        QueuedExecutor queued = new QueuedExecutor();
        String running = first.builtIn(queued).start();

        assertThatThrownBy(() -> second.builtIn(queued).start())
                .isInstanceOfSatisfying(
                        EvaluationRunningException.class,
                        e -> assertThat(e.runIds()).containsExactly(running));
    }

    @Test
    void start_afterOtherFinished_collects() {
        QueuedExecutor queued = new QueuedExecutor();
        first.collect(queued).start(new CollectCommand("jobsch", false));
        queued.runAll();

        List<String> runIds = second.collect(queued).start(new CollectCommand("swissdevjobs", false));

        assertThat(runIds).hasSize(1);
    }

    @Test
    void startScheduled_bothForOneMoment_oneCollectionAndNoOtherRun() throws Exception {
        Instant due = Instant.now().truncatedTo(ChronoUnit.MINUTES);
        QueuedExecutor queued = new QueuedExecutor();

        List<Optional<List<String>>> started = together(
                () -> first.collect(queued).startScheduled(due),
                () -> second.collect(queued).startScheduled(due));
        queued.runAll();
        Optional<List<String>> afterFinished = second.collect(queued).startScheduled(due);

        assertThat(started)
                .filteredOn(Optional::isPresent)
                .singleElement()
                .satisfies(runIds -> assertThat(runIds)
                        .get()
                        .asInstanceOf(InstanceOfAssertFactories.LIST)
                        .hasSize(2));
        assertThat(afterFinished).isEmpty();
        assertThat(mongo.findAll(RunDocument.class))
                .hasSize(2)
                .allSatisfy(run -> assertThat(run.toDomain().status()).isEqualTo(RunStatus.OK));
    }

    @Test
    void resetLimits_onOne_isSeenByTheOtherWithoutTouchingTheSource() {
        Instant resetAt = first.limitsReset().resetLimits("jobsch").limitsResetAt();

        assertThat(second.overview("jobsch"))
                .satisfies(overview -> assertThat(overview.limitsResetAt()).isEqualTo(resetAt))
                .satisfies(overview -> assertThat(overview.config().version()).isZero());
    }

    @Test
    void resetLimits_otherCollecting_isRefused() {
        first.collect(new QueuedExecutor()).start(CollectCommand.ALL);

        assertThatThrownBy(() -> second.limitsReset().resetLimits("jobsch"))
                .isInstanceOf(CollectionInProgressException.class);
    }

    @Test
    void stop_takenByTheOther_endsTheCollectionStopped() {
        QueuedExecutor queued = new QueuedExecutor();
        String runId =
                first.collect(queued).start(new CollectCommand("jobsch", false)).getFirst();
        String launchId = first.runs.findById(runId).orElseThrow().launchId();

        second.collect(queued).stop(launchId);
        queued.runAll();

        assertThat(first.runs.findById(runId)).get(RunAssert.RUN).isOk().hasMarks(RunMark.STOPPED, RunMark.SKIPPED);
    }

    @Test
    void failInterruptedRuns_otherCollecting_keepsItsRun() {
        QueuedExecutor queued = new QueuedExecutor();
        String runId =
                first.collect(queued).start(new CollectCommand("jobsch", false)).getFirst();

        second.collect(queued).failInterruptedRuns();

        assertThat(first.runs.findById(runId)).get(RunAssert.RUN).hasStatus(RunStatus.RUNNING);
    }

    @Test
    void failInterruptedRuns_nobodyCollecting_failsRunLeftRunning() {
        Run stale =
                first.runs.insert(RunFixture.collect().startedAt(Instant.now()).build());

        int failed = second.collect(new QueuedExecutor()).failInterruptedRuns();

        assertThat(failed).isEqualTo(1);
        assertThat(first.runs.findById(stale.id())).get(RunAssert.RUN).hasStatus(RunStatus.FAILED);
    }

    @Test
    void migrate_bothAtOnce_runEachStepOnce() throws Exception {
        List<Integer> versions = together(
                () -> first.migration().migrate(), () -> second.migration().migrate());

        assertThat(stepsRun).containsExactly(1, 2);
        assertThat(versions).containsExactly(2, 2);
        assertThat(first.schema.version()).isEqualTo(2);
    }

    @Test
    void load_presetOnBothAtOnce_addsEverythingOnce() throws Exception {
        mongo.getCollectionNames()
                .forEach(name -> mongo.remove(new org.springframework.data.mongodb.core.query.Query(), name));
        ConfigArchive archive = new ConfigArchive(
                List.of(
                        SourceConfigFixture.create().withId("jobsch").build(),
                        SourceConfigFixture.create().withId("linkedin").build()),
                SettingsFixture.create().build(),
                CriteriaFixture.create().build(),
                List.of(
                        CompanyFixture.create().unsaved().withName("Example AG").build(),
                        CompanyFixture.create().unsaved().withName("Other SA").build()));

        List<PresetLoad> loads = together(
                () -> first.preset(archive).load(Path.of("preset")),
                () -> second.preset(archive).load(Path.of("preset")));

        assertThat(first.sources.findAll()).hasSize(2);
        assertThat(first.criteria.findAll()).hasSize(1);
        assertThat(first.companies.findAll()).extracting(Company::name).containsExactly("Example AG", "Other SA");
        assertThat(loads)
                .extracting(PresetLoad::sources)
                .containsExactlyInAnyOrder(
                        loads.get(0).sources(), 2 - loads.get(0).sources());
        assertThat(loads.stream().filter(PresetLoad::settings)).hasSize(1);
    }

    private final class Instance {

        final MongoVacancyRepository vacancies = new MongoVacancyRepository(mongo);
        final MongoCompanyRepository companies = new MongoCompanyRepository(mongo);
        final MongoPlaceRepository places = new MongoPlaceRepository(mongo);
        final MongoCriteriaRepository criteria = new MongoCriteriaRepository(mongo);
        final MongoApplicationRepository applications = new MongoApplicationRepository(mongo);
        final MongoRunRepository runs = new MongoRunRepository(mongo);
        final MongoSettingsRepository settings = new MongoSettingsRepository(mongo);
        final MongoSourceConfigRepository sources = new MongoSourceConfigRepository(mongo, id -> id);
        final SpellingRecognition recognition = new SpellingRecognition(
                new PlaceStores(places, vacancies, sources),
                new FakeTownRepository().downloads(places, Clock.systemUTC()),
                new SourceCountries(Map.of("hhru", Set.of("RU"))),
                Clock.systemUTC());
        final MongoCompanyLogoStore logos = new MongoCompanyLogoStore(mongo);
        final MongoLimitResets resets = new MongoLimitResets(mongo);
        final ShedLocks locks = new ShedLocks(databases);
        final MongoCollectLock collectLock = new MongoCollectLock(locks);
        final MongoSchemaStore schema = new MongoSchemaStore(mongo, locks);
        final PipelineClock pipelineClock = new PipelineClock(settings, Clock.systemUTC());
        final EvaluationService evaluation = new EvaluationService(
                new EvaluationStores(vacancies, criteria, runs),
                new CompanyFacts(companies, applications, pipelineClock),
                new SpellingQueue(
                        new PlaceStores(places, vacancies, sources),
                        new FakeTownRepository().downloads(places, Clock.systemUTC()),
                        new SourceCountries(Map.of()),
                        Clock.systemUTC()),
                new CityPlacesService(places),
                Clock.systemUTC());
        final CompanyService companyService = new CompanyService(
                new CompanyStores(companies, vacancies, applications, logos),
                new TakenNames(companies, settings),
                pipelineClock);

        List<String> takeFilterBatchesOfFiveUntilNoneLeft() {
            List<String> taken = new ArrayList<>();
            while (true) {
                List<String> batch = evaluation
                        .nextBatch(EvaluationStage.FILTER, 5, null)
                        .map(found ->
                                found.vacancies().stream().map(Vacancy::id).toList())
                        .orElse(List.of());
                if (batch.isEmpty()) {
                    return taken;
                }
                taken.addAll(batch);
            }
        }

        ModelAccess modelAccess() {
            MongoModelKeyRepository keys = new MongoModelKeyRepository(mongo, cipher);
            MongoModelSettingsRepository modelSettings = new MongoModelSettingsRepository(mongo);
            FakeModelTables tables =
                    new FakeModelTables(ModelTableFixture.create().build());
            return new ModelAccess(
                    modelSettings,
                    keys,
                    tables,
                    new ModelKeyService(
                            keys,
                            new ModelSettingsService(
                                    modelSettings, new PreferenceTables(Set.of(ProviderKind.ANTHROPIC))),
                            new FakeModelCatalog(),
                            new UnknownModelsLine(tables),
                            Clock.systemUTC()));
        }

        BuiltInEvaluationService builtIn(java.util.concurrent.Executor executor) {
            SpellingQueue spellings = new SpellingQueue(
                    new PlaceStores(places, vacancies, sources),
                    new FakeTownRepository().downloads(places, Clock.systemUTC()),
                    new SourceCountries(Map.of()),
                    Clock.systemUTC());
            return new BuiltInEvaluationService(
                    modelAccess(),
                    new BuiltInSteps(
                            new WaitingWork(evaluation, spellings),
                            new FakeEvaluationModel(),
                            new EvaluationGuides(),
                            new StepSaving(companyService, new TranslationService(vacancies, Clock.systemUTC())),
                            new StepStores(criteria, settings, vacancies, pipelineClock)),
                    new MongoEvaluateLock(locks),
                    new BuiltInJournal(
                            runs, new MongoRefusalResets(mongo), Clock.systemUTC(), new MongoModelCallJournal(mongo)),
                    executor);
        }

        Boolean recognizeSpellings() {
            recognition.recognizeWaiting();
            return true;
        }

        CollectService collect(java.util.concurrent.Executor executor) {
            CollectJournal journal = new CollectJournal(runs, resets, Clock.systemUTC());
            SourceCollections collections = new SourceCollections(
                    new CollectStores(vacancies, runs, criteria),
                    new Registries(
                            new CompanyRegistry(companies),
                            new PlaceLocator(places, vacancies, recognition, Clock.systemUTC()),
                            new DuplicateChecks(vacancies, places, new MongoDuplicateDecisionRepository(mongo))),
                    new SourcePacing(
                            new MongoRequestBudget(mongo),
                            duration -> {},
                            () -> 0L,
                            new PipelineClock(settings, Clock.systemUTC())),
                    new CardScreeningParts(
                            modelAccess(),
                            new FakeEvaluationModel(),
                            new EvaluationGuides(),
                            new CityPlacesService(places)),
                    Clock.systemUTC());
            SourceAdapters adapters =
                    new SourceAdapters(List.of(new FakeVacancySource("jobsch"), new FakeVacancySource("swissdevjobs")));
            CollectPreparation preparation = new CollectPreparation(
                    settings,
                    new SourceSelection(sources, adapters),
                    vacancies,
                    applications,
                    new LaunchRuns(
                            journal,
                            collections,
                            new CompanyLogoService(
                                    new LogoStores(companies, vacancies, logos),
                                    new FakeLogoDownloader(),
                                    new FakeHomePageReader(),
                                    new PipelineClock(settings, Clock.systemUTC()),
                                    duration -> {}),
                            recognition,
                            new FakeTownRepository().downloads(places, Clock.systemUTC())));
            return new CollectService(collectLock, journal, preparation, executor, Clock.systemUTC());
        }

        final SourceUsage usage = new SourceUsage(
                runs, new MongoRequestBudget(mongo), resets, pipelineClock, new MongoVacancyRepository(mongo));
        final SourceAdapters jobschOnly = new SourceAdapters(List.of(new FakeVacancySource("jobsch")));

        SourceLimitsReset limitsReset() {
            return new SourceLimitsReset(
                    sources, jobschOnly, collectLock, new CollectJournal(runs, resets, Clock.systemUTC()), usage);
        }

        SourceOverview overview(String source) {
            return usage.overview(sources.findById(source).orElseThrow(), jobschOnly);
        }

        SchemaMigrationService migration() {
            return new SchemaMigrationService(
                    schema,
                    List.of(
                            new SchemaStep(1, "first", () -> stepWaitingForOtherInstance(1)),
                            new SchemaStep(2, "second", () -> lastStep(2))),
                    TwoInstancesTest.this::waitForLastStep);
        }

        PresetService preset(ConfigArchive archive) {
            return new PresetService(
                    directory -> archive, new ConfigStores(sources, settings, criteria, companies), Clock.systemUTC());
        }
    }
}
