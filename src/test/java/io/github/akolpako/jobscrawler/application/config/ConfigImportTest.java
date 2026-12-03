package io.github.akolpako.jobscrawler.application.config;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.entry;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

import io.github.akolpako.jobscrawler.application.fake.FakeCompanyRepository;
import io.github.akolpako.jobscrawler.application.fake.FakeCriteriaRepository;
import io.github.akolpako.jobscrawler.application.fake.FakeSettingsRepository;
import io.github.akolpako.jobscrawler.application.fake.FakeSourceConfigRepository;
import io.github.akolpako.jobscrawler.application.port.in.config.ArchiveImport;
import io.github.akolpako.jobscrawler.application.port.in.evaluation.ManageCriteriaUseCase;
import io.github.akolpako.jobscrawler.application.port.out.config.ConfigArchive;
import io.github.akolpako.jobscrawler.domain.company.Company;
import io.github.akolpako.jobscrawler.domain.config.Settings;
import io.github.akolpako.jobscrawler.domain.config.SourceConfig;
import io.github.akolpako.jobscrawler.domain.config.TitleRules;
import io.github.akolpako.jobscrawler.domain.evaluation.Criteria;
import io.github.akolpako.jobscrawler.domain.fixture.CompanyFixture;
import io.github.akolpako.jobscrawler.domain.fixture.CriteriaFixture;
import io.github.akolpako.jobscrawler.domain.fixture.SettingsFixture;
import io.github.akolpako.jobscrawler.domain.fixture.SourceConfigFixture;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class ConfigImportTest {

    private static final int ARCHIVE_SCHEMA = 8;
    private static final Settings ARCHIVE_SETTINGS = SettingsFixture.create()
            .withTitleRules(new TitleRules(List.of("java"), List.of("junior"), List.of()))
            .withCompanySuffixes("AG")
            .build();
    private static final SourceConfig ARCHIVE_JOBSCH =
            SourceConfigFixture.create().withId("jobsch").withKeywords("kotlin").build();
    private static final Criteria ARCHIVE_CRITERIA = CriteriaFixture.create().build();
    private static final Company KNOWN_UNDER_SUFFIX = CompanyFixture.create()
            .unsaved()
            .withName("Example Post AG")
            .withWatch()
            .build();
    private static final Company UNKNOWN =
            CompanyFixture.create().unsaved().withName("Example Search").build();
    private static final ConfigArchive ARCHIVE = new ConfigArchive(
            List.of(ARCHIVE_JOBSCH), ARCHIVE_SETTINGS, ARCHIVE_CRITERIA, List.of(KNOWN_UNDER_SUFFIX, UNKNOWN));

    private final FakeSettingsRepository settings = new FakeSettingsRepository();
    private final FakeSourceConfigRepository sources = new FakeSourceConfigRepository();
    private final FakeCompanyRepository companies = new FakeCompanyRepository();
    private final ManageCriteriaUseCase criteria = mock(ManageCriteriaUseCase.class);
    private final ConfigImport configImport =
            new ConfigImport(new ConfigStores(sources, settings, new FakeCriteriaRepository(), companies), criteria);

    private Company stored;

    @BeforeEach
    void storeConfiguration() {
        settings.save(SettingsFixture.create().build());
        sources.save(SourceConfigFixture.create()
                .withId("jobsch")
                .withKeywords("java")
                .build());
        sources.save(SourceConfigFixture.create().withId("linkedin").build());
        stored = companies.insert(
                CompanyFixture.create().unsaved().withName("Example Post").build());
    }

    @Test
    void apply_storedSettings_replacesThemWithArchive() {
        configImport.apply(ARCHIVE, ARCHIVE_SCHEMA);

        assertThat(settings.find()).contains(ARCHIVE_SETTINGS.withVersion(1L));
    }

    @Test
    void apply_noSettings_savesArchive() {
        FakeSettingsRepository empty = new FakeSettingsRepository();
        ConfigImport intoEmpty =
                new ConfigImport(new ConfigStores(sources, empty, new FakeCriteriaRepository(), companies), criteria);

        intoEmpty.apply(ARCHIVE, ARCHIVE_SCHEMA);

        assertThat(empty.find()).contains(ARCHIVE_SETTINGS.withVersion(0L));
    }

    @Test
    void apply_sourceOfArchive_replacesStoredOneAndKeepsOthers() {
        configImport.apply(ARCHIVE, ARCHIVE_SCHEMA);

        assertThat(sources.findAll())
                .containsExactly(
                        ARCHIVE_JOBSCH.withVersion(1L),
                        SourceConfigFixture.create().withId("linkedin").build().withVersion(0L));
    }

    @Test
    void apply_criteriaOfArchive_savesThemWithReevaluation() {
        configImport.apply(ARCHIVE, ARCHIVE_SCHEMA);

        verify(criteria).save(ARCHIVE_CRITERIA, true);
    }

    @Test
    void apply_archiveWithoutCriteria_savesNone() {
        configImport.apply(new ConfigArchive(List.of(), ARCHIVE_SETTINGS, null, List.of()), ARCHIVE_SCHEMA);

        verify(criteria, never()).save(any(), anyBoolean());
    }

    @Test
    void apply_companies_addsOnlyUnknownOnesByNamesOfArchiveSettings() {
        configImport.apply(ARCHIVE, ARCHIVE_SCHEMA);

        assertThat(companies.findAll()).extracting(Company::name).containsExactly("Example Post", "Example Search");
        assertThat(companies.findById(stored.id())).contains(stored);
    }

    @Test
    void apply_archive_reportsWhatWasWritten() {
        ArchiveImport done = configImport.apply(ARCHIVE, ARCHIVE_SCHEMA);

        assertThat(done.written())
                .containsExactly(
                        entry("settings", 1L), entry("sources", 1L), entry("criteria", 1L), entry("companies", 1L));
    }
}
