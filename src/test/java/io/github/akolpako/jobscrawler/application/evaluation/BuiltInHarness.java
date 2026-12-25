package io.github.akolpako.jobscrawler.application.evaluation;

import static io.github.akolpako.jobscrawler.application.fake.StoredVacancies.store;

import io.github.akolpako.jobscrawler.application.company.CompanyFacts;
import io.github.akolpako.jobscrawler.application.company.CompanyService;
import io.github.akolpako.jobscrawler.application.company.CompanyStores;
import io.github.akolpako.jobscrawler.application.company.TakenNames;
import io.github.akolpako.jobscrawler.application.fake.FakeApplicationRepository;
import io.github.akolpako.jobscrawler.application.fake.FakeCompanyLogoStore;
import io.github.akolpako.jobscrawler.application.fake.FakeCompanyRepository;
import io.github.akolpako.jobscrawler.application.fake.FakeCriteriaRepository;
import io.github.akolpako.jobscrawler.application.fake.FakeEvaluateLock;
import io.github.akolpako.jobscrawler.application.fake.FakeEvaluationModel;
import io.github.akolpako.jobscrawler.application.fake.FakeModelCallJournal;
import io.github.akolpako.jobscrawler.application.fake.FakeModelCatalog;
import io.github.akolpako.jobscrawler.application.fake.FakeModelKeyRepository;
import io.github.akolpako.jobscrawler.application.fake.FakeModelSettingsRepository;
import io.github.akolpako.jobscrawler.application.fake.FakeModelTables;
import io.github.akolpako.jobscrawler.application.fake.FakePlaceRepository;
import io.github.akolpako.jobscrawler.application.fake.FakeRefusalResets;
import io.github.akolpako.jobscrawler.application.fake.FakeRunRepository;
import io.github.akolpako.jobscrawler.application.fake.FakeSettingsRepository;
import io.github.akolpako.jobscrawler.application.fake.FakeSourceConfigRepository;
import io.github.akolpako.jobscrawler.application.fake.FakeTownRepository;
import io.github.akolpako.jobscrawler.application.fake.FakeVacancyRepository;
import io.github.akolpako.jobscrawler.application.fake.MutableClock;
import io.github.akolpako.jobscrawler.application.fake.QueuedExecutor;
import io.github.akolpako.jobscrawler.application.model.ModelAccess;
import io.github.akolpako.jobscrawler.application.model.ModelKeyService;
import io.github.akolpako.jobscrawler.application.model.ModelSettingsService;
import io.github.akolpako.jobscrawler.application.model.UnknownModelsLine;
import io.github.akolpako.jobscrawler.application.place.CityPlacesService;
import io.github.akolpako.jobscrawler.application.place.PlaceStores;
import io.github.akolpako.jobscrawler.application.place.SourceCountries;
import io.github.akolpako.jobscrawler.application.place.SpellingQueue;
import io.github.akolpako.jobscrawler.application.port.out.evaluation.EvaluationModel;
import io.github.akolpako.jobscrawler.application.port.out.evaluation.ModelCallJournal;
import io.github.akolpako.jobscrawler.application.port.out.model.ModelTables;
import io.github.akolpako.jobscrawler.application.shared.PipelineClock;
import io.github.akolpako.jobscrawler.application.vacancy.TranslationService;
import io.github.akolpako.jobscrawler.domain.fixture.Journey;
import io.github.akolpako.jobscrawler.domain.fixture.Journeys;
import io.github.akolpako.jobscrawler.domain.fixture.ModelKeyFixture;
import io.github.akolpako.jobscrawler.domain.fixture.ModelTableFixture;
import io.github.akolpako.jobscrawler.domain.fixture.OfferedModelFixture;
import io.github.akolpako.jobscrawler.domain.model.OfferedModel;
import io.github.akolpako.jobscrawler.domain.model.PreferenceTables;
import io.github.akolpako.jobscrawler.domain.model.ProviderKind;
import io.github.akolpako.jobscrawler.domain.run.Run;
import io.github.akolpako.jobscrawler.domain.vacancy.Vacancy;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.Executor;
import java.util.concurrent.RejectedExecutionException;
import org.junit.jupiter.api.BeforeEach;

/** The assembly of the built-in evaluation the {@code BuiltInEvaluationService*Test} classes share. */
abstract class BuiltInHarness {

    static final Instant NOW = Instant.parse("2026-12-05T10:00:00Z");
    static final OfferedModel HAIKU = OfferedModelFixture.of(ModelTableFixture.HAIKU, "Claude Haiku 5.5", "haiku")
            .build();
    static final OfferedModel SONNET = OfferedModelFixture.of(ModelTableFixture.SONNET, "Claude Sonnet 5.5", "sonnet")
            .build();
    static final OfferedModel OPUS = OfferedModelFixture.of(ModelTableFixture.OPUS, "Claude Opus 5.5", "opus")
            .build();
    static final OfferedModel UNKNOWN_SONNET = OfferedModelFixture.of(
                    "claude-sonnet-5-7", "Claude Sonnet 5.7", "sonnet")
            .build();

    final Journeys journeys = new Journeys();
    final MutableClock clock = new MutableClock(NOW);
    final FakeVacancyRepository vacancies = new FakeVacancyRepository();
    final FakeRunRepository runs = new FakeRunRepository();
    final FakeCriteriaRepository criteria = new FakeCriteriaRepository();
    final FakePlaceRepository places = new FakePlaceRepository();
    final FakeModelKeyRepository keys = new FakeModelKeyRepository();
    final FakeModelSettingsRepository settings = new FakeModelSettingsRepository();
    final FakeModelTables tables =
            new FakeModelTables(ModelTableFixture.create().build());
    final FakeModelCatalog catalog = new FakeModelCatalog();
    final FakeEvaluateLock lock = new FakeEvaluateLock();
    final QueuedExecutor executor = new QueuedExecutor();
    final FakeEvaluationModel model = new FakeEvaluationModel();
    final FakeSettingsRepository mainSettings = new FakeSettingsRepository();
    final FakeCompanyRepository companies = new FakeCompanyRepository();
    final PipelineClock calendar = new PipelineClock(mainSettings, clock);
    final FakeRefusalResets resets = new FakeRefusalResets();
    final FakeModelCallJournal modelCalls = new FakeModelCallJournal();
    final BuiltInJournal journal = new BuiltInJournal(runs, resets, clock, modelCalls);
    Vacancy first;
    final BuiltInEvaluationService service = service(executor, vacancies);

    /** The evaluation the agent uses, on the same stores as the run. */
    EvaluationService agent() {
        return evaluationOf(vacancies);
    }

    private SpellingQueue spellingsOf(FakeVacancyRepository vacanciesOf) {
        return new SpellingQueue(
                new PlaceStores(places, vacanciesOf, new FakeSourceConfigRepository()),
                new FakeTownRepository().downloads(places, clock),
                new SourceCountries(Map.of()),
                clock);
    }

    private EvaluationService evaluationOf(FakeVacancyRepository vacanciesOf) {
        return new EvaluationService(
                new EvaluationStores(vacanciesOf, criteria, runs),
                new CompanyFacts(companies, new FakeApplicationRepository(), calendar),
                spellingsOf(vacanciesOf),
                new CityPlacesService(places),
                clock);
    }

    BuiltInEvaluationService service(Executor runsOn, FakeVacancyRepository vacanciesOf) {
        return service(runsOn, vacanciesOf, journal);
    }

    /** The service of the harness over another model and other tables of models. */
    BuiltInEvaluationService serviceOver(EvaluationModel modelOf, ModelTables tablesOf) {
        return service(executor, vacancies, journal, modelOf, tablesOf);
    }

    /** The service of the harness writing the calls to a model to another journal. */
    BuiltInEvaluationService serviceWith(ModelCallJournal calls) {
        return service(executor, vacancies, new BuiltInJournal(runs, resets, clock, calls));
    }

    private BuiltInEvaluationService service(
            Executor runsOn, FakeVacancyRepository vacanciesOf, BuiltInJournal journalOf) {
        return service(runsOn, vacanciesOf, journalOf, model, tables);
    }

    private BuiltInEvaluationService service(
            Executor runsOn,
            FakeVacancyRepository vacanciesOf,
            BuiltInJournal journalOf,
            EvaluationModel modelOf,
            ModelTables tablesOf) {
        ModelKeyService keyModels = new ModelKeyService(
                keys,
                new ModelSettingsService(settings, new PreferenceTables(Set.of(ProviderKind.ANTHROPIC))),
                catalog,
                new UnknownModelsLine(tablesOf),
                clock);
        return new BuiltInEvaluationService(
                new ModelAccess(settings, keys, tablesOf, keyModels),
                new BuiltInSteps(
                        new WaitingWork(evaluationOf(vacanciesOf), spellingsOf(vacanciesOf)),
                        modelOf,
                        new EvaluationGuides(),
                        new StepSaving(
                                new CompanyService(
                                        new CompanyStores(
                                                companies,
                                                vacanciesOf,
                                                new FakeApplicationRepository(),
                                                new FakeCompanyLogoStore()),
                                        new TakenNames(companies, mainSettings),
                                        calendar),
                                new TranslationService(vacanciesOf, clock)),
                        new StepStores(criteria, mainSettings, vacanciesOf, calendar)),
                lock,
                journalOf,
                runsOn);
    }

    @BeforeEach
    void keyCriteriaAndWork() {
        criteria.insert(Journey.CRITERIA);
        keys.save(ModelKeyFixture.create().build());
        first = store(vacancies, journeys.discovered(NOW).fetched());
        catalog.offers(List.of(HAIKU, SONNET, OPUS));
    }

    Run startedAndRun() {
        String runId = service.start();
        executor.runAll();
        return runs.get(runId);
    }

    static final class RejectingExecutor implements Executor {

        @Override
        public void execute(Runnable task) {
            throw new RejectedExecutionException("shut down");
        }
    }
}
