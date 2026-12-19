package io.github.akolpako.jobscrawler.application.config;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.willThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;

import io.github.akolpako.jobscrawler.application.collect.SourceAdapters;
import io.github.akolpako.jobscrawler.application.fake.FakeSourceConfigRepository;
import io.github.akolpako.jobscrawler.application.fake.FakeVacancySource;
import io.github.akolpako.jobscrawler.application.port.in.config.ArchiveScope;
import io.github.akolpako.jobscrawler.application.port.in.config.CollectionCount;
import io.github.akolpako.jobscrawler.application.port.in.config.ImportPreview;
import io.github.akolpako.jobscrawler.application.port.in.evaluation.ManageCriteriaUseCase;
import io.github.akolpako.jobscrawler.application.port.out.config.ArchiveManifest;
import io.github.akolpako.jobscrawler.application.port.out.config.ArchiveRefusal;
import io.github.akolpako.jobscrawler.application.port.out.config.ArchivedSwitches;
import io.github.akolpako.jobscrawler.application.port.out.config.ConfigArchive;
import io.github.akolpako.jobscrawler.application.port.out.config.ConfigArchiveReader;
import io.github.akolpako.jobscrawler.application.port.out.config.DatabaseArchiveLoader;
import io.github.akolpako.jobscrawler.application.port.out.config.InvalidArchiveException;
import io.github.akolpako.jobscrawler.domain.config.Schedule;
import io.github.akolpako.jobscrawler.domain.config.SourceConfig;
import io.github.akolpako.jobscrawler.domain.evaluation.Criteria;
import io.github.akolpako.jobscrawler.domain.fixture.CriteriaFixture;
import io.github.akolpako.jobscrawler.domain.fixture.SettingsFixture;
import io.github.akolpako.jobscrawler.domain.fixture.SourceConfigFixture;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.SequencedMap;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.EnumSource;

class ArchivePreviewTest {

    private static final Path ARCHIVE = Path.of("archive");
    private static final ArchiveManifest FULL =
            new ArchiveManifest(ArchiveScope.FULL, 8, "2026-11-27T09:00:00Z", counts("vacancies", 2L, "towns", 3L));
    private static final ArchiveManifest CONFIG =
            new ArchiveManifest(ArchiveScope.CONFIG, 8, null, counts("settings", 1L, "sources", 2L));
    private static final ArchivedSwitches NOTHING_ON = new ArchivedSwitches(List.of(), false);
    private static final Criteria ARCHIVED_CRITERIA =
            CriteriaFixture.create().withNotes("Be strict.").build();
    private static final ConfigArchive CONFIG_ARCHIVE =
            new ConfigArchive(List.of(), SettingsFixture.create().build(), null, List.of());

    private final DatabaseArchiveLoader loader = mock(DatabaseArchiveLoader.class);
    private final ConfigArchiveReader configReader = mock(ConfigArchiveReader.class);
    private final ManageCriteriaUseCase criteria = mock(ManageCriteriaUseCase.class);
    private final FakeSourceConfigRepository sources = new FakeSourceConfigRepository();
    private final ArchivePreview preview = new ArchivePreview(
            loader,
            configReader,
            criteria,
            sources,
            new SourceAdapters(List.of(new FakeVacancySource("jobsch"), new FakeVacancySource("linkedin"))));

    @Nested
    class FullArchive {

        @BeforeEach
        void archiveIsFull() {
            given(loader.manifest(ARCHIVE)).willReturn(FULL);
            given(loader.switches(ARCHIVE, FULL)).willReturn(NOTHING_ON);
        }

        @Test
        void of_fullArchive_comparesManifestWithStoredCounts() {
            given(loader.storedCounts(ArchiveScope.FULL)).willReturn(counts("vacancies", 5L, "applications", 1L));

            ImportPreview result = preview.of(ARCHIVE);

            assertThat(result)
                    .isEqualTo(new ImportPreview(
                            ArchiveScope.FULL,
                            8,
                            "2026-11-27T09:00:00Z",
                            List.of(new CollectionCount("vacancies", 2, 5), new CollectionCount("applications", 0, 1)),
                            0,
                            List.of(),
                            false));
        }

        @Test
        void of_fullArchive_checksEveryFile() {
            preview.of(ARCHIVE);

            verify(loader).check(ARCHIVE, FULL);
        }
    }

    @Nested
    class OfConfigArchive {

        @BeforeEach
        void archiveIsConfig() {
            given(loader.manifest(ARCHIVE)).willReturn(CONFIG);
            given(configReader.read(ARCHIVE)).willReturn(CONFIG_ARCHIVE);
        }

        @Test
        void of_configArchive_readsItAsConfigArchive() {
            preview.of(ARCHIVE);

            verify(configReader).read(ARCHIVE);
        }

        @Test
        void of_configArchiveWithCriteria_countsReevaluationByArchiveCriteriaAndWindow() {
            given(configReader.read(ARCHIVE))
                    .willReturn(new ConfigArchive(
                            List.of(),
                            SettingsFixture.create().withReevaluateDays(30).build(),
                            ARCHIVED_CRITERIA,
                            List.of()));
            given(criteria.reevaluationCount(ARCHIVED_CRITERIA, 30)).willReturn(12);

            ImportPreview result = preview.of(ARCHIVE);

            assertThat(result.reevaluation()).isEqualTo(12);
        }

        @Test
        void of_configArchiveWithoutCriteria_reevaluatesNothing() {
            ImportPreview result = preview.of(ARCHIVE);

            assertThat(result.reevaluation()).isZero();
        }

        @Test
        void of_sourceOffInArchive_isNotSwitchedOn() {
            given(configReader.read(ARCHIVE))
                    .willReturn(new ConfigArchive(
                            List.of(SourceConfigFixture.create().disabled().build()),
                            SettingsFixture.create().build(),
                            null,
                            List.of()));

            ImportPreview result = preview.of(ARCHIVE);

            assertThat(result.switchedOnSources()).isEmpty();
        }

        @Test
        void of_invalidConfigArchive_isRefused() {
            willThrow(new InvalidArchiveException(ArchiveRefusal.ONE_SETTINGS.with("settings.jsonl", 0)))
                    .given(configReader)
                    .read(ARCHIVE);

            assertThatThrownBy(() -> preview.of(ARCHIVE))
                    .isInstanceOf(InvalidArchiveException.class)
                    .hasMessage("settings.jsonl must hold exactly one document, found 0");
        }
    }

    @Nested
    class Switches {

        @ParameterizedTest
        @EnumSource(ArchiveScope.class)
        void of_sourceOffHereAndOnInArchive_isSwitchedOn(ArchiveScope scope) {
            sources.replace(SourceConfigFixture.create().disabled().build());
            givenArchive(scope, false, "jobsch");

            ImportPreview result = preview.of(ARCHIVE);

            assertThat(result.switchedOnSources()).containsExactly("jobsch");
        }

        @ParameterizedTest
        @EnumSource(ArchiveScope.class)
        void of_sourceAbsentHereAndOnInArchive_isSwitchedOn(ArchiveScope scope) {
            givenArchive(scope, false, "jobsch");

            ImportPreview result = preview.of(ARCHIVE);

            assertThat(result.switchedOnSources()).containsExactly("jobsch");
        }

        @ParameterizedTest
        @EnumSource(ArchiveScope.class)
        void of_sourceOnHereAndInArchive_isNotSwitchedOn(ArchiveScope scope) {
            sources.replace(SourceConfigFixture.create().build());
            givenArchive(scope, false, "jobsch");

            ImportPreview result = preview.of(ARCHIVE);

            assertThat(result.switchedOnSources()).isEmpty();
        }

        @ParameterizedTest
        @EnumSource(ArchiveScope.class)
        void of_sourceWithoutAdapterOnInArchive_isNotSwitchedOn(ArchiveScope scope) {
            givenArchive(scope, false, "unknown-board");

            ImportPreview result = preview.of(ARCHIVE);

            assertThat(result.switchedOnSources()).isEmpty();
        }

        @ParameterizedTest
        @EnumSource(ArchiveScope.class)
        void of_severalSources_ordersThemById(ArchiveScope scope) {
            givenArchive(scope, false, "linkedin", "jobsch");

            ImportPreview result = preview.of(ARCHIVE);

            assertThat(result.switchedOnSources()).containsExactly("jobsch", "linkedin");
        }

        @ParameterizedTest
        @CsvSource({"CONFIG, true", "CONFIG, false", "FULL, true", "FULL, false"})
        void of_archive_answersScheduleOfArchive(ArchiveScope scope, boolean enabled) {
            givenArchive(scope, enabled);

            ImportPreview result = preview.of(ARCHIVE);

            assertThat(result.scheduleEnabled()).isEqualTo(enabled);
        }
    }

    private void givenArchive(ArchiveScope scope, boolean scheduleEnabled, String... enabledSources) {
        switch (scope) {
            case CONFIG -> {
                given(loader.manifest(ARCHIVE)).willReturn(CONFIG);
                given(configReader.read(ARCHIVE)).willReturn(configArchive(scheduleEnabled, enabledSources));
            }
            case FULL -> {
                given(loader.manifest(ARCHIVE)).willReturn(FULL);
                given(loader.switches(ARCHIVE, FULL))
                        .willReturn(new ArchivedSwitches(List.of(enabledSources), scheduleEnabled));
            }
        }
    }

    private static ConfigArchive configArchive(boolean scheduleEnabled, String... enabledSources) {
        List<SourceConfig> archived = Arrays.stream(enabledSources)
                .map(id -> SourceConfigFixture.create().withId(id).build())
                .toList();
        Schedule schedule = new Schedule(scheduleEnabled, Schedule.DEFAULT.cron(), Schedule.DEFAULT.zone());
        return new ConfigArchive(
                archived, SettingsFixture.create().withSchedule(schedule).build(), null, List.of());
    }

    private static SequencedMap<String, Long> counts(String first, long firstCount, String second, long secondCount) {
        SequencedMap<String, Long> counts = new LinkedHashMap<>();
        counts.put(first, firstCount);
        counts.put(second, secondCount);
        return counts;
    }
}
