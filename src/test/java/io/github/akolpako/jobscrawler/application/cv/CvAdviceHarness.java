package io.github.akolpako.jobscrawler.application.cv;

import io.github.akolpako.jobscrawler.application.fake.FakeCvAdviceLock;
import io.github.akolpako.jobscrawler.application.fake.FakeCvAdviceModel;
import io.github.akolpako.jobscrawler.application.fake.FakeCvFitRepository;
import io.github.akolpako.jobscrawler.application.fake.FakeCvRepository;
import io.github.akolpako.jobscrawler.application.fake.FakeModelCatalog;
import io.github.akolpako.jobscrawler.application.fake.FakeModelKeyRepository;
import io.github.akolpako.jobscrawler.application.fake.FakeModelSettingsRepository;
import io.github.akolpako.jobscrawler.application.fake.FakeModelTables;
import io.github.akolpako.jobscrawler.application.fake.FakeRunRepository;
import io.github.akolpako.jobscrawler.application.fake.FakeSettingsRepository;
import io.github.akolpako.jobscrawler.application.fake.FakeVacancyRepository;
import io.github.akolpako.jobscrawler.application.fake.MutableClock;
import io.github.akolpako.jobscrawler.application.fake.QueuedExecutor;
import io.github.akolpako.jobscrawler.application.model.ModelAccess;
import io.github.akolpako.jobscrawler.application.model.ModelKeyService;
import io.github.akolpako.jobscrawler.application.model.ModelSettingsService;
import io.github.akolpako.jobscrawler.application.model.UnknownModelsLine;
import io.github.akolpako.jobscrawler.application.port.out.cv.CvAdviceModel;
import io.github.akolpako.jobscrawler.application.port.out.cv.CvFitRepository;
import io.github.akolpako.jobscrawler.application.port.out.cv.CvRepository;
import io.github.akolpako.jobscrawler.application.port.out.model.ModelTables;
import io.github.akolpako.jobscrawler.application.port.out.run.RunRepository;
import io.github.akolpako.jobscrawler.domain.cv.CvChecks;
import io.github.akolpako.jobscrawler.domain.cv.CvSection;
import io.github.akolpako.jobscrawler.domain.cv.SectionDictionary;
import io.github.akolpako.jobscrawler.domain.fixture.CvFixture;
import io.github.akolpako.jobscrawler.domain.fixture.ModelKeyFixture;
import io.github.akolpako.jobscrawler.domain.fixture.ModelTableFixture;
import io.github.akolpako.jobscrawler.domain.fixture.OfferedModelFixture;
import io.github.akolpako.jobscrawler.domain.model.PreferenceTables;
import io.github.akolpako.jobscrawler.domain.model.ProviderKind;
import java.time.Instant;
import java.util.Arrays;
import java.util.List;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.junit.jupiter.api.BeforeEach;

/** The assembly of the CV advice the {@code CvAdvice*Test} classes share. */
abstract class CvAdviceHarness {

    static final Instant NOW = Instant.parse("2026-12-06T10:00:00Z");
    static final SectionDictionary SECTIONS = new SectionDictionary(Arrays.stream(CvSection.values())
            .collect(Collectors.toMap(Function.identity(), section -> List.of(section.name()))));

    final MutableClock clock = new MutableClock(NOW);
    final FakeCvRepository records = new FakeCvRepository();
    final FakeCvFitRepository fits = new FakeCvFitRepository();
    final FakeVacancyRepository vacancies = new FakeVacancyRepository();
    final FakeRunRepository runs = new FakeRunRepository();
    final FakeModelKeyRepository keys = new FakeModelKeyRepository();
    final FakeModelSettingsRepository settings = new FakeModelSettingsRepository();
    final FakeModelTables tables =
            new FakeModelTables(ModelTableFixture.create().build());
    final FakeModelCatalog catalog = new FakeModelCatalog();
    final FakeCvAdviceLock lock = new FakeCvAdviceLock();
    final QueuedExecutor executor = new QueuedExecutor();
    final FakeCvAdviceModel model = new FakeCvAdviceModel();

    CvAdviceService serviceOver(RunRepository journalRuns, CvFitRepository storedFits, CvRepository storedCvs) {
        return service(
                new CvAdviceStores(storedCvs, storedFits, vacancies, new FakeSettingsRepository()),
                journalRuns,
                model,
                tables);
    }

    /** The service of the harness over another model and other tables of models. */
    CvAdviceService serviceOver(CvAdviceModel modelOf, ModelTables tablesOf) {
        return service(
                new CvAdviceStores(records, fits, vacancies, new FakeSettingsRepository()), runs, modelOf, tablesOf);
    }

    private CvAdviceService service(
            CvAdviceStores stores, RunRepository journalRuns, CvAdviceModel modelOf, ModelTables tablesOf) {
        return new CvAdviceService(
                new CvAdviceParts(
                        new ModelAccess(
                                settings,
                                keys,
                                tablesOf,
                                new ModelKeyService(
                                        keys,
                                        new ModelSettingsService(
                                                settings, new PreferenceTables(Set.of(ProviderKind.ANTHROPIC))),
                                        catalog,
                                        new UnknownModelsLine(tablesOf),
                                        clock)),
                        modelOf,
                        new CvGuides(),
                        new CvChecks(SECTIONS)),
                stores,
                new CvAdviceJournal(journalRuns, clock),
                lock,
                executor);
    }

    @BeforeEach
    void keyModelsAndCv() {
        keys.save(ModelKeyFixture.create().build());
        catalog.offers(List.of(
                OfferedModelFixture.of(ModelTableFixture.HAIKU, "Claude Haiku 5.5", "haiku")
                        .build(),
                OfferedModelFixture.of(ModelTableFixture.SONNET, "Claude Sonnet 5.5", "sonnet")
                        .build()));
        records.save(CvFixture.create().build());
    }
}
