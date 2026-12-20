package io.github.akolpako.jobscrawler.application.config;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.BDDMockito.given;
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
import io.github.akolpako.jobscrawler.application.port.in.config.ConfigureUseCase;
import io.github.akolpako.jobscrawler.application.port.in.config.ImportPreview;
import io.github.akolpako.jobscrawler.application.port.in.config.MigrateSchemaUseCase;
import io.github.akolpako.jobscrawler.application.port.in.evaluation.ManageCriteriaUseCase;
import io.github.akolpako.jobscrawler.application.port.out.config.ArchiveManifest;
import io.github.akolpako.jobscrawler.application.port.out.config.ConfigArchive;
import io.github.akolpako.jobscrawler.application.port.out.config.ConfigArchiveReader;
import io.github.akolpako.jobscrawler.application.port.out.config.DatabaseArchiveLoader;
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

    private final DatabaseArchiveLoader loader = mock(DatabaseArchiveLoader.class);
    private final ConfigArchiveReader configReader = mock(ConfigArchiveReader.class);
    private final FakeSettingsRepository settings = new FakeSettingsRepository();
    private final ArchivePreview archivePreview = mock(ArchivePreview.class);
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
                    mock(ConfigureUseCase.class),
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
            archivePreview);

    @Test
    void preview_archive_answersItsPreview() {
        ImportPreview expected = new ImportPreview(ArchiveScope.CONFIG, 8, null, List.of(), 0, List.of("jobsch"), true);
        given(archivePreview.of(ARCHIVE)).willReturn(expected);

        ImportPreview result = service.preview(ARCHIVE);

        assertThat(result).isEqualTo(expected);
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
