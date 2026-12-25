package io.github.akolpako.jobscrawler.application.collect;

import io.github.akolpako.jobscrawler.application.company.CompanyLogoService;
import io.github.akolpako.jobscrawler.application.company.CompanyRegistry;
import io.github.akolpako.jobscrawler.application.company.LogoStores;
import io.github.akolpako.jobscrawler.application.duplicate.DuplicateChecks;
import io.github.akolpako.jobscrawler.application.evaluation.EvaluationGuides;
import io.github.akolpako.jobscrawler.application.fake.FakeApplicationRepository;
import io.github.akolpako.jobscrawler.application.fake.FakeCollectLock;
import io.github.akolpako.jobscrawler.application.fake.FakeCompanyLogoStore;
import io.github.akolpako.jobscrawler.application.fake.FakeCompanyRepository;
import io.github.akolpako.jobscrawler.application.fake.FakeCriteriaRepository;
import io.github.akolpako.jobscrawler.application.fake.FakeDuplicateDecisionRepository;
import io.github.akolpako.jobscrawler.application.fake.FakeEvaluationModel;
import io.github.akolpako.jobscrawler.application.fake.FakeHomePageReader;
import io.github.akolpako.jobscrawler.application.fake.FakeLimitResets;
import io.github.akolpako.jobscrawler.application.fake.FakeLogoDownloader;
import io.github.akolpako.jobscrawler.application.fake.FakeModelCatalog;
import io.github.akolpako.jobscrawler.application.fake.FakeModelKeyRepository;
import io.github.akolpako.jobscrawler.application.fake.FakeModelSettingsRepository;
import io.github.akolpako.jobscrawler.application.fake.FakeModelTables;
import io.github.akolpako.jobscrawler.application.fake.FakePlaceRepository;
import io.github.akolpako.jobscrawler.application.fake.FakeRequestBudget;
import io.github.akolpako.jobscrawler.application.fake.FakeRunRepository;
import io.github.akolpako.jobscrawler.application.fake.FakeSettingsRepository;
import io.github.akolpako.jobscrawler.application.fake.FakeSourceConfigRepository;
import io.github.akolpako.jobscrawler.application.fake.FakeTownRepository;
import io.github.akolpako.jobscrawler.application.fake.FakeVacancyRepository;
import io.github.akolpako.jobscrawler.application.fake.FakeVacancySource;
import io.github.akolpako.jobscrawler.application.fake.MutableClock;
import io.github.akolpako.jobscrawler.application.model.ModelAccess;
import io.github.akolpako.jobscrawler.application.model.ModelKeyService;
import io.github.akolpako.jobscrawler.application.model.ModelSettingsService;
import io.github.akolpako.jobscrawler.application.model.UnknownModelsLine;
import io.github.akolpako.jobscrawler.application.place.CityPlacesService;
import io.github.akolpako.jobscrawler.application.place.PlaceLocator;
import io.github.akolpako.jobscrawler.application.place.PlaceStores;
import io.github.akolpako.jobscrawler.application.place.SourceCountries;
import io.github.akolpako.jobscrawler.application.place.SpellingRecognition;
import io.github.akolpako.jobscrawler.application.place.TownFileService;
import io.github.akolpako.jobscrawler.application.place.UserCountries;
import io.github.akolpako.jobscrawler.application.port.in.collect.CollectCommand;
import io.github.akolpako.jobscrawler.application.port.out.collect.RequestBudget;
import io.github.akolpako.jobscrawler.application.port.out.collect.SourceUnavailableException;
import io.github.akolpako.jobscrawler.application.port.out.config.SettingsRepository;
import io.github.akolpako.jobscrawler.application.port.out.duplicate.DuplicateDecisionRepository;
import io.github.akolpako.jobscrawler.application.port.out.evaluation.EvaluationModel;
import io.github.akolpako.jobscrawler.application.port.out.model.ModelTables;
import io.github.akolpako.jobscrawler.application.port.out.place.PlaceRepository;
import io.github.akolpako.jobscrawler.application.port.out.run.RunRepository;
import io.github.akolpako.jobscrawler.application.shared.PipelineClock;
import io.github.akolpako.jobscrawler.application.shared.Sleeper;
import io.github.akolpako.jobscrawler.domain.config.TitleRules;
import io.github.akolpako.jobscrawler.domain.fixture.ModelTableFixture;
import io.github.akolpako.jobscrawler.domain.fixture.SettingsFixture;
import io.github.akolpako.jobscrawler.domain.fixture.SourceConfigFixture;
import io.github.akolpako.jobscrawler.domain.fixture.VacancyCardFixture;
import io.github.akolpako.jobscrawler.domain.model.PreferenceTables;
import io.github.akolpako.jobscrawler.domain.model.ProviderKind;
import io.github.akolpako.jobscrawler.domain.run.Run;
import io.github.akolpako.jobscrawler.domain.vacancy.VacancyCard;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.Executor;
import java.util.random.RandomGenerator;
import java.util.stream.IntStream;
import org.junit.jupiter.api.BeforeEach;

abstract class CollectHarness {

    static final Instant NOW = Instant.parse("2026-11-14T08:00:00Z");
    static final Instant LATER = Instant.parse("2026-11-15T08:00:00Z");
    static final TitleRules RULES = VacancyCardFixture.RULES;
    static final RandomGenerator NO_JITTER = () -> 0L;
    static final Executor DIRECT = Runnable::run;
    static final CollectCommand DRY_RUN = new CollectCommand(null, true);

    final FakeSourceConfigRepository sourceConfigs = new FakeSourceConfigRepository();
    final FakeSettingsRepository settings = new FakeSettingsRepository();
    final FakeVacancyRepository vacancies = new FakeVacancyRepository();
    final FakeRunRepository runs = new FakeRunRepository();
    final FakeRequestBudget budget = new FakeRequestBudget();
    final FakeLimitResets resets = new FakeLimitResets();
    final FakeCompanyRepository companies = new FakeCompanyRepository();
    final CompanyRegistry registry = new CompanyRegistry(companies);
    final FakePlaceRepository places = new FakePlaceRepository();
    final FakeDuplicateDecisionRepository decisions = new FakeDuplicateDecisionRepository();
    final FakeApplicationRepository applications = new FakeApplicationRepository();
    final FakeCompanyLogoStore logos = new FakeCompanyLogoStore();
    final FakeLogoDownloader logoDownloader = new FakeLogoDownloader();
    final FakeCollectLock collectLock = new FakeCollectLock();
    final FakeCriteriaRepository criteria = new FakeCriteriaRepository();
    final List<Duration> sleeps = new ArrayList<>();
    final FakeVacancySource jobsch = new FakeVacancySource("jobsch");
    final FakeVacancySource swissdevjobs = new FakeVacancySource("swissdevjobs");
    final MutableClock clock = new MutableClock(NOW);
    final FakeTownRepository towns = new FakeTownRepository();
    final FakeModelKeyRepository keys = new FakeModelKeyRepository();
    final FakeModelSettingsRepository modelSettings = new FakeModelSettingsRepository();
    final FakeModelTables tables =
            new FakeModelTables(ModelTableFixture.create().build());
    final FakeModelCatalog catalog = new FakeModelCatalog();
    final FakeEvaluationModel model = new FakeEvaluationModel();
    EvaluationModel modelInUse = model;
    ModelTables tablesInUse = tables;
    SettingsRepository settingsInUse = settings;
    PlaceRepository placesInUse = places;
    DuplicateDecisionRepository decisionsInUse = decisions;
    RunRepository journal = runs;
    RequestBudget budgetInUse = budget;
    Executor executor = DIRECT;
    Sleeper sleeper = this::recordSlice;
    private int sentBeforeTheWait = -1;
    RandomGenerator random = NO_JITTER;

    @BeforeEach
    void configure() {
        settings.replace(SettingsFixture.create().withTitleRules(RULES).build());
        sourceConfigs.replace(SourceConfigFixture.create().withId("jobsch").build());
    }

    CollectService service() {
        CollectJournal collectJournal = new CollectJournal(journal, resets, clock);
        SpellingRecognition recognition = recognition();
        SourceCollections collections = new SourceCollections(
                new CollectStores(vacancies, journal, criteria),
                new Registries(
                        registry,
                        new PlaceLocator(placesInUse, vacancies, recognition, clock),
                        new DuplicateChecks(vacancies, placesInUse, decisionsInUse)),
                new SourcePacing(budgetInUse, sleeper, random, new PipelineClock(settingsInUse, clock)),
                cardParts(),
                clock);
        CollectPreparation preparation = new CollectPreparation(
                settingsInUse,
                new SourceSelection(sourceConfigs, new SourceAdapters(List.of(jobsch, swissdevjobs))),
                vacancies,
                applications,
                new LaunchRuns(
                        collectJournal,
                        collections,
                        new CompanyLogoService(
                                new LogoStores(companies, vacancies, logos),
                                logoDownloader,
                                new FakeHomePageReader(),
                                new PipelineClock(settingsInUse, clock),
                                sleeper),
                        recognition,
                        townFiles()));
        return new CollectService(collectLock, collectJournal, preparation, executor, clock);
    }

    private SpellingRecognition recognition() {
        return new SpellingRecognition(
                new PlaceStores(placesInUse, vacancies, sourceConfigs), townFiles(), ofSites(), clock);
    }

    private TownFileService townFiles() {
        return towns.downloads(new UserCountries(placesInUse, sourceConfigs, ofSites()), clock);
    }

    private SourceCountries ofSites() {
        return new SourceCountries(Map.of(jobsch.id(), jobsch.countries()));
    }

    private CardScreeningParts cardParts() {
        ModelKeyService keyModels = new ModelKeyService(
                keys,
                new ModelSettingsService(modelSettings, new PreferenceTables(Set.of(ProviderKind.ANTHROPIC))),
                catalog,
                new UnknownModelsLine(tablesInUse),
                clock);
        return new CardScreeningParts(
                new ModelAccess(modelSettings, keys, tablesInUse, keyModels),
                modelInUse,
                new EvaluationGuides(),
                new CityPlacesService(placesInUse));
    }

    void recordSlice(Duration slice) {
        int sent = jobsch.requests().size() + swissdevjobs.requests().size();
        if (sent == sentBeforeTheWait) {
            sleeps.addLast(sleeps.removeLast().plus(slice));
        } else {
            sleeps.add(slice);
        }
        sentBeforeTheWait = sent;
    }

    CollectService serviceAt(Instant now) {
        clock.set(now);
        return service();
    }

    List<Run> runsOf(List<String> runIds) {
        return runIds.stream().map(runs::get).toList();
    }

    static VacancyCard card(String externalId) {
        return VacancyCardFixture.create().withExternalId(externalId).build();
    }

    void oneCardPerPage(int pages) {
        jobsch.withResultPages(
                "java",
                IntStream.range(0, pages)
                        .mapToObj(page -> List.of(card("p" + page)))
                        .toList());
    }

    void twoEngineersAndAJunior() {
        jobsch.withPages(
                        "java",
                        List.of(card("a1"), card("a2")),
                        List.of(VacancyCardFixture.create()
                                .withExternalId("a3")
                                .withRole("Junior Engineer")
                                .build()))
                .withText("a1", "Java and Spring.")
                .withText("a2", "Kotlin and Java.");
    }

    static SourceUnavailableException unavailable() {
        return new SourceUnavailableException("jobs.ch answered 503");
    }
}
