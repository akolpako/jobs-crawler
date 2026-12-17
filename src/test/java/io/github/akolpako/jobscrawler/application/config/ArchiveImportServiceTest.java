package io.github.akolpako.jobscrawler.application.config;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.willThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

import io.github.akolpako.jobscrawler.application.collect.CollectJournal;
import io.github.akolpako.jobscrawler.application.cv.CvAdviceJournal;
import io.github.akolpako.jobscrawler.application.evaluation.BuiltInJournal;
import io.github.akolpako.jobscrawler.application.fake.FakeCollectLock;
import io.github.akolpako.jobscrawler.application.fake.FakeCompanyRepository;
import io.github.akolpako.jobscrawler.application.fake.FakeCriteriaRepository;
import io.github.akolpako.jobscrawler.application.fake.FakeEvaluateLock;
import io.github.akolpako.jobscrawler.application.fake.FakeLimitResets;
import io.github.akolpako.jobscrawler.application.fake.FakeModelCallJournal;
import io.github.akolpako.jobscrawler.application.fake.FakeRefusalResets;
import io.github.akolpako.jobscrawler.application.fake.FakeRunRepository;
import io.github.akolpako.jobscrawler.application.fake.FakeSchemaStore;
import io.github.akolpako.jobscrawler.application.fake.FakeSettingsRepository;
import io.github.akolpako.jobscrawler.application.fake.FakeSourceConfigRepository;
import io.github.akolpako.jobscrawler.application.port.in.config.ArchiveScope;
import io.github.akolpako.jobscrawler.application.port.in.config.CollectionCount;
import io.github.akolpako.jobscrawler.application.port.in.config.ImportPreview;
import io.github.akolpako.jobscrawler.application.port.in.config.MigrateSchemaUseCase;
import io.github.akolpako.jobscrawler.application.port.in.evaluation.ManageCriteriaUseCase;
import io.github.akolpako.jobscrawler.application.port.out.config.ArchiveManifest;
import io.github.akolpako.jobscrawler.application.port.out.config.ArchiveRefusal;
import io.github.akolpako.jobscrawler.application.port.out.config.ConfigArchive;
import io.github.akolpako.jobscrawler.application.port.out.config.ConfigArchiveReader;
import io.github.akolpako.jobscrawler.application.port.out.config.DatabaseArchiveLoader;
import io.github.akolpako.jobscrawler.application.port.out.config.InvalidArchiveException;
import io.github.akolpako.jobscrawler.domain.evaluation.Criteria;
import io.github.akolpako.jobscrawler.domain.fixture.CriteriaFixture;
import io.github.akolpako.jobscrawler.domain.fixture.SettingsFixture;
import java.nio.file.Path;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.SequencedMap;
import org.junit.jupiter.api.Test;

class ArchiveImportServiceTest {

    private static final Path ARCHIVE = Path.of("archive");
    private static final Instant NOW = Instant.parse("2026-11-27T10:00:00Z");
    private static final ArchiveManifest FULL =
            new ArchiveManifest(ArchiveScope.FULL, 8, "2026-11-27T09:00:00Z", counts("vacancies", 2L, "towns", 3L));
    private static final ArchiveManifest CONFIG =
            new ArchiveManifest(ArchiveScope.CONFIG, 8, null, counts("settings", 1L, "sources", 2L));
    private static final ConfigArchive CONFIG_ARCHIVE =
            new ConfigArchive(List.of(), SettingsFixture.create().build(), null, List.of());
    private static final Criteria ARCHIVED_CRITERIA =
            CriteriaFixture.create().withNotes("Be strict.").build();
    private static final ConfigArchive CONFIG_ARCHIVE_WITH_CRITERIA = new ConfigArchive(
            List.of(), SettingsFixture.create().withReevaluateDays(30).build(), ARCHIVED_CRITERIA, List.of());

    private final DatabaseArchiveLoader loader = mock(DatabaseArchiveLoader.class);
    private final ConfigArchiveReader configReader = mock(ConfigArchiveReader.class);
    private final FakeSettingsRepository settings = new FakeSettingsRepository();
    private final ManageCriteriaUseCase criteria = mock(ManageCriteriaUseCase.class);
    private final ArchiveImportService service = new ArchiveImportService(
            loader,
            configReader,
            new ConfigImport(
                    new ConfigStores(
                            new FakeSourceConfigRepository(),
                            settings,
                            new FakeCriteriaRepository(),
                            new FakeCompanyRepository()),
                    mock(ManageCriteriaUseCase.class)),
            new FullImport(
                    loader,
                    new FakeSchemaStore(8),
                    mock(MigrateSchemaUseCase.class),
                    new ImportLocks(
                            new FakeCollectLock(),
                            new CollectJournal(
                                    new FakeRunRepository(), new FakeLimitResets(), Clock.fixed(NOW, ZoneOffset.UTC)),
                            new FakeEvaluateLock(),
                            new BuiltInJournal(
                                    new FakeRunRepository(),
                                    new FakeRefusalResets(),
                                    Clock.fixed(NOW, ZoneOffset.UTC),
                                    new FakeModelCallJournal()),
                            new CvAdviceJournal(new FakeRunRepository(), Clock.fixed(NOW, ZoneOffset.UTC)))),
            criteria);

    @Test
    void preview_fullArchive_comparesManifestWithStoredCounts() {
        given(loader.manifest(ARCHIVE)).willReturn(FULL);
        given(loader.storedCounts(ArchiveScope.FULL)).willReturn(counts("vacancies", 5L, "applications", 1L));

        ImportPreview preview = service.preview(ARCHIVE);

        assertThat(preview)
                .isEqualTo(new ImportPreview(
                        ArchiveScope.FULL,
                        8,
                        "2026-11-27T09:00:00Z",
                        List.of(new CollectionCount("vacancies", 2, 5), new CollectionCount("applications", 0, 1)),
                        0));
    }

    @Test
    void preview_fullArchive_checksEveryFile() {
        given(loader.manifest(ARCHIVE)).willReturn(FULL);

        service.preview(ARCHIVE);

        verify(loader).check(ARCHIVE, FULL);
    }

    @Test
    void preview_configArchive_readsItAsConfigArchive() {
        given(loader.manifest(ARCHIVE)).willReturn(CONFIG);
        given(configReader.read(ARCHIVE)).willReturn(CONFIG_ARCHIVE);

        service.preview(ARCHIVE);

        verify(configReader).read(ARCHIVE);
    }

    @Test
    void preview_configArchiveWithCriteria_countsReevaluationByArchiveCriteriaAndWindow() {
        given(loader.manifest(ARCHIVE)).willReturn(CONFIG);
        given(configReader.read(ARCHIVE)).willReturn(CONFIG_ARCHIVE_WITH_CRITERIA);
        given(criteria.reevaluationCount(ARCHIVED_CRITERIA, 30)).willReturn(12);

        ImportPreview preview = service.preview(ARCHIVE);

        assertThat(preview.reevaluation()).isEqualTo(12);
    }

    @Test
    void preview_configArchiveWithoutCriteria_reevaluatesNothing() {
        given(loader.manifest(ARCHIVE)).willReturn(CONFIG);
        given(configReader.read(ARCHIVE)).willReturn(CONFIG_ARCHIVE);

        ImportPreview preview = service.preview(ARCHIVE);

        assertThat(preview.reevaluation()).isZero();
    }

    @Test
    void preview_invalidConfigArchive_isRefused() {
        given(loader.manifest(ARCHIVE)).willReturn(CONFIG);
        willThrow(new InvalidArchiveException(ArchiveRefusal.ONE_SETTINGS.with("settings.jsonl", 0)))
                .given(configReader)
                .read(ARCHIVE);

        assertThatThrownBy(() -> service.preview(ARCHIVE))
                .isInstanceOf(InvalidArchiveException.class)
                .hasMessage("settings.jsonl must hold exactly one document, found 0");
    }

    @Test
    void importArchive_configArchive_replacesConfigurationOnly() {
        given(loader.manifest(ARCHIVE)).willReturn(CONFIG);
        given(configReader.read(ARCHIVE)).willReturn(CONFIG_ARCHIVE);

        service.importArchive(ARCHIVE);

        assertThat(settings.find()).isPresent();
        verify(loader, never()).stage(any(), any());
    }

    @Test
    void importArchive_fullArchive_stagesIt() {
        given(loader.manifest(ARCHIVE)).willReturn(FULL);

        service.importArchive(ARCHIVE);

        verify(loader).stage(ARCHIVE, FULL);
    }

    private static SequencedMap<String, Long> counts(String first, long firstCount, String second, long secondCount) {
        SequencedMap<String, Long> counts = new LinkedHashMap<>();
        counts.put(first, firstCount);
        counts.put(second, secondCount);
        return counts;
    }
}
