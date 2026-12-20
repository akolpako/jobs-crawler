package io.github.akolpako.jobscrawler.application.config;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.willThrow;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

import io.github.akolpako.jobscrawler.application.collect.CollectJournal;
import io.github.akolpako.jobscrawler.application.cv.CvAdviceJournal;
import io.github.akolpako.jobscrawler.application.evaluation.BuiltInJournal;
import io.github.akolpako.jobscrawler.application.fake.FakeCollectLock;
import io.github.akolpako.jobscrawler.application.fake.FakeEvaluateLock;
import io.github.akolpako.jobscrawler.application.fake.FakeLimitResets;
import io.github.akolpako.jobscrawler.application.fake.FakeModelCallJournal;
import io.github.akolpako.jobscrawler.application.fake.FakeRefusalResets;
import io.github.akolpako.jobscrawler.application.fake.FakeRunRepository;
import io.github.akolpako.jobscrawler.application.fake.FakeSchemaStore;
import io.github.akolpako.jobscrawler.application.port.in.collect.CollectionInProgressException;
import io.github.akolpako.jobscrawler.application.port.in.config.ArchiveScope;
import io.github.akolpako.jobscrawler.application.port.in.config.ConfigureUseCase;
import io.github.akolpako.jobscrawler.application.port.in.config.MigrateSchemaUseCase;
import io.github.akolpako.jobscrawler.application.port.in.evaluation.EvaluationRunningException;
import io.github.akolpako.jobscrawler.application.port.out.config.ArchiveManifest;
import io.github.akolpako.jobscrawler.application.port.out.config.ArchiveRefusal;
import io.github.akolpako.jobscrawler.application.port.out.config.DatabaseArchiveLoader;
import io.github.akolpako.jobscrawler.application.port.out.config.InvalidArchiveException;
import io.github.akolpako.jobscrawler.domain.assertion.RunAssert;
import io.github.akolpako.jobscrawler.domain.fixture.RunFixture;
import io.github.akolpako.jobscrawler.domain.run.Run;
import io.github.akolpako.jobscrawler.domain.run.StopReason;
import java.nio.file.Path;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicBoolean;
import org.junit.jupiter.api.Test;
import org.mockito.InOrder;

class FullImportTest {

    private static final Path ARCHIVE = Path.of("archive");
    private static final Instant NOW = Instant.parse("2026-11-27T10:00:00Z");
    private static final ArchiveManifest SCHEMA_4_ARCHIVE =
            new ArchiveManifest(ArchiveScope.FULL, 4, null, new LinkedHashMap<>(Map.of("vacancies", 2L)));

    private final DatabaseArchiveLoader loader = mock(DatabaseArchiveLoader.class);
    private final MigrateSchemaUseCase migrate = mock(MigrateSchemaUseCase.class);
    private final ConfigureUseCase configure = mock(ConfigureUseCase.class);
    private final FakeSchemaStore schema = new FakeSchemaStore(8);
    private final FakeCollectLock collectLock = new FakeCollectLock();
    private final FakeEvaluateLock evaluateLock = new FakeEvaluateLock();
    private final FakeRunRepository runs = new FakeRunRepository();
    private final FullImport fullImport = new FullImport(
            loader,
            schema,
            migrate,
            configure,
            new ImportLocks(
                    collectLock,
                    new CollectJournal(runs, new FakeLimitResets(), Clock.fixed(NOW, ZoneOffset.UTC)),
                    evaluateLock,
                    new BuiltInJournal(
                            runs,
                            new FakeRefusalResets(),
                            Clock.fixed(NOW, ZoneOffset.UTC),
                            new FakeModelCallJournal()),
                    new CvAdviceJournal(runs, Clock.fixed(NOW, ZoneOffset.UTC))));

    @Test
    void apply_archive_replacesThenMigratesThenIndexesThenAddsMissingSources() {
        fullImport.apply(ARCHIVE, SCHEMA_4_ARCHIVE);

        InOrder order = inOrder(loader, migrate, configure);
        order.verify(loader).stage(ARCHIVE, SCHEMA_4_ARCHIVE);
        order.verify(loader).replace();
        order.verify(migrate).migrate();
        order.verify(loader).createIndexes();
        order.verify(configure).addMissingSources();
        order.verify(loader).discard();
    }

    @Test
    void apply_archive_addsMissingSourcesWithBothLocksHeld() {
        AtomicBoolean bothHeld = new AtomicBoolean();
        given(configure.addMissingSources()).willAnswer(call -> {
            bothHeld.set(collectLock.held() && evaluateLock.held());
            return List.of("tecnoempleo");
        });

        fullImport.apply(ARCHIVE, SCHEMA_4_ARCHIVE);

        assertThat(bothHeld).isTrue();
    }

    @Test
    void apply_archiveOfOlderSchema_setsSchemaNumberToArchive() {
        fullImport.apply(ARCHIVE, SCHEMA_4_ARCHIVE);

        assertThat(schema.recorded()).containsExactly(4);
    }

    @Test
    void apply_archiveWithRunningCollectRun_failsIt() {
        Run running = runs.insert(RunFixture.collect().build());

        fullImport.apply(ARCHIVE, SCHEMA_4_ARCHIVE);

        RunAssert.assertThat(runs.get(running.id())).hasFailedWith("The server stopped while the run was in progress");
    }

    @Test
    void apply_archiveWithRunningCvAdviceCall_endsItInterrupted() {
        Run running = runs.insert(RunFixture.cvReview().build());

        fullImport.apply(ARCHIVE, SCHEMA_4_ARCHIVE);

        RunAssert.assertThat(runs.get(running.id()))
                .hasFailedWith("The server stopped while the call was going")
                .hasCvAdviceEnded(StopReason.INTERRUPTED);
    }

    @Test
    void apply_archiveWithRunningBuiltInRun_endsItInterrupted() {
        Run running = runs.insert(RunFixture.builtIn().build());

        fullImport.apply(ARCHIVE, SCHEMA_4_ARCHIVE);

        RunAssert.assertThat(runs.get(running.id()))
                .hasFailedWith("The server stopped while the run was going")
                .hasStopReason(StopReason.INTERRUPTED);
    }

    @Test
    void apply_builtInEvaluationRunning_isRefusedWithoutStagingAndKeepsCollectLockFree() {
        Run running = runs.insert(RunFixture.builtIn().build());
        evaluateLock.tryAcquire();

        assertThatThrownBy(() -> fullImport.apply(ARCHIVE, SCHEMA_4_ARCHIVE))
                .isInstanceOfSatisfying(
                        EvaluationRunningException.class,
                        e -> assertThat(e.runIds()).containsExactly(running.id()));
        verify(loader, never()).stage(any(), any());
        assertThat(collectLock.held()).isFalse();
    }

    @Test
    void apply_archive_releasesEvaluateLock() {
        fullImport.apply(ARCHIVE, SCHEMA_4_ARCHIVE);

        assertThat(evaluateLock.held()).isFalse();
    }

    @Test
    void apply_archive_reportsCountsOfManifest() {
        assertThat(fullImport.apply(ARCHIVE, SCHEMA_4_ARCHIVE).written()).containsExactly(Map.entry("vacancies", 2L));
    }

    @Test
    void apply_archive_releasesCollectLock() {
        fullImport.apply(ARCHIVE, SCHEMA_4_ARCHIVE);

        assertThat(collectLock.held()).isFalse();
    }

    @Test
    void apply_collectionInProgress_isRefusedWithoutStaging() {
        Run running = runs.insert(RunFixture.collect().build());
        collectLock.tryAcquire();

        assertThatThrownBy(() -> fullImport.apply(ARCHIVE, SCHEMA_4_ARCHIVE))
                .isInstanceOf(CollectionInProgressException.class)
                .hasMessage("A collection is already running: runs " + running.id());
        verify(loader, never()).stage(any(), any());
    }

    @Test
    void apply_archiveRefusedWhileStaging_replacesNothingAndDiscardsStaged() {
        willThrow(new InvalidArchiveException(ArchiveRefusal.NO_ID.with("towns.jsonl", 3)))
                .given(loader)
                .stage(ARCHIVE, SCHEMA_4_ARCHIVE);

        assertThatThrownBy(() -> fullImport.apply(ARCHIVE, SCHEMA_4_ARCHIVE))
                .isInstanceOf(InvalidArchiveException.class);
        verify(loader, never()).replace();
        verify(configure, never()).addMissingSources();
        verify(loader).discard();
        assertThat(schema.version()).isEqualTo(8);
        assertThat(collectLock.held()).isFalse();
    }
}
