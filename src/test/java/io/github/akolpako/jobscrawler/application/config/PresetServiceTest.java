package io.github.akolpako.jobscrawler.application.config;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import io.github.akolpako.jobscrawler.application.fake.FakeCompanyRepository;
import io.github.akolpako.jobscrawler.application.fake.FakeCriteriaRepository;
import io.github.akolpako.jobscrawler.application.fake.FakeSettingsRepository;
import io.github.akolpako.jobscrawler.application.fake.FakeSourceConfigRepository;
import io.github.akolpako.jobscrawler.application.port.in.config.PresetLoad;
import io.github.akolpako.jobscrawler.application.port.out.config.ArchiveRefusal;
import io.github.akolpako.jobscrawler.application.port.out.config.ConfigArchive;
import io.github.akolpako.jobscrawler.application.port.out.config.ConfigArchiveReader;
import io.github.akolpako.jobscrawler.application.port.out.config.InvalidArchiveException;
import io.github.akolpako.jobscrawler.domain.company.Company;
import io.github.akolpako.jobscrawler.domain.config.Settings;
import io.github.akolpako.jobscrawler.domain.config.SourceConfig;
import io.github.akolpako.jobscrawler.domain.config.TitleRules;
import io.github.akolpako.jobscrawler.domain.evaluation.Criteria;
import io.github.akolpako.jobscrawler.domain.evaluation.CriteriaVersion;
import io.github.akolpako.jobscrawler.domain.fixture.CompanyFixture;
import io.github.akolpako.jobscrawler.domain.fixture.CriteriaFixture;
import io.github.akolpako.jobscrawler.domain.fixture.SettingsFixture;
import io.github.akolpako.jobscrawler.domain.fixture.SourceConfigFixture;
import java.nio.file.Path;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

class PresetServiceTest {

    private static final Path PRESET = Path.of("preset");
    private static final Instant NOW = Instant.parse("2026-11-14T10:00:00Z");
    private static final SourceConfig JOBSCH =
            SourceConfigFixture.create().withId("jobsch").build();
    private static final SourceConfig LINKEDIN =
            SourceConfigFixture.create().withId("linkedin").build();
    private static final Settings PRESET_SETTINGS = SettingsFixture.create()
            .withTitleRules(new TitleRules(List.of("java"), List.of("junior"), List.of("java")))
            .withCompanySuffixes("AG")
            .build();
    private static final Criteria PRESET_CRITERIA = CriteriaFixture.create().build();
    private static final Company TARGET = CompanyFixture.create()
            .unsaved()
            .withName("Example Post")
            .withAliases("Muster Post")
            .withTarget("Bern", null)
            .build();
    private static final Company WATCHED = CompanyFixture.create()
            .unsaved()
            .withName("Example Search")
            .withWatch()
            .build();
    private static final ConfigArchive ARCHIVE =
            new ConfigArchive(List.of(JOBSCH, LINKEDIN), PRESET_SETTINGS, PRESET_CRITERIA, List.of(TARGET, WATCHED));

    private final FakeSourceConfigRepository sources = new FakeSourceConfigRepository();
    private final FakeSettingsRepository settings = new FakeSettingsRepository();
    private final FakeCriteriaRepository criteria = new FakeCriteriaRepository();
    private final FakeCompanyRepository companies = new FakeCompanyRepository();
    private final PresetService service = service(preset -> ARCHIVE);

    private PresetService service(ConfigArchiveReader reader) {
        return new PresetService(
                reader, new ConfigStores(sources, settings, criteria, companies), Clock.fixed(NOW, ZoneOffset.UTC));
    }

    @Nested
    class EmptyDatabase {

        @Test
        void load_savesSources() {
            service.load(PRESET);

            assertThat(sources.findAll()).containsExactly(JOBSCH.withVersion(0L), LINKEDIN.withVersion(0L));
        }

        @Test
        void load_savesSettings() {
            service.load(PRESET);

            assertThat(settings.find()).contains(PRESET_SETTINGS.withVersion(0L));
        }

        @Test
        void load_savesCriteriaAsFirstVersion() {
            service.load(PRESET);

            assertThat(criteria.findAll()).containsExactly(new CriteriaVersion(1, NOW, PRESET_CRITERIA));
        }

        @Test
        void load_savesCompanies() {
            service.load(PRESET);

            assertThat(companies.findAll()).extracting(Company::name).containsExactly("Example Post", "Example Search");
        }

        @Test
        void load_reportsEverythingAdded() {
            PresetLoad load = service.load(PRESET);

            assertThat(load).isEqualTo(new PresetLoad(true, 2, true, 2));
        }

        @Test
        void load_presetWithoutCriteria_savesNoCriteria() {
            PresetService withoutCriteria =
                    service(preset -> new ConfigArchive(List.of(JOBSCH), PRESET_SETTINGS, null, List.of()));

            withoutCriteria.load(PRESET);

            assertThat(criteria.findActive()).isEmpty();
        }
    }

    @Nested
    class ConfiguredDatabase {

        @Test
        void load_secondTime_addsNothing() {
            service.load(PRESET);

            PresetLoad second = service.load(PRESET);

            assertThat(second.nothingAdded()).isTrue();
        }

        @Test
        void load_settingsStored_keepsThem() {
            Settings stored =
                    SettingsFixture.create().withTitleRules(TitleRules.empty()).build();
            Settings saved = settings.save(stored);

            service.load(PRESET);

            assertThat(settings.find()).contains(saved);
        }

        @Test
        void load_sourceStored_keepsItAndAddsMissing() {
            SourceConfig stored =
                    SourceConfigFixture.create().withId("jobsch").disabled().build();
            SourceConfig saved = sources.save(stored);

            service.load(PRESET);

            assertThat(sources.findAll()).containsExactly(saved, LINKEDIN.withVersion(0L));
        }

        @Test
        void load_criteriaStored_keepsThem() {
            CriteriaVersion stored = CriteriaFixture.create().firstVersion(Instant.parse("2026-11-13T10:00:00Z"));
            criteria.insert(stored);

            service.load(PRESET);

            assertThat(criteria.findAll()).containsExactly(stored);
        }

        @Test
        void load_companyStoredUnderAlias_addsOnlyMissing() {
            companies.insert(Company.named("Muster Post AG"));

            service.load(PRESET);

            assertThat(companies.findAll())
                    .extracting(Company::name)
                    .containsExactly("Example Search", "Muster Post AG");
        }

        @Test
        void load_partlyConfigured_reportsWhatWasAdded() {
            settings.save(PRESET_SETTINGS);
            sources.save(JOBSCH);
            companies.insert(TARGET);

            PresetLoad load = service.load(PRESET);

            assertThat(load).isEqualTo(new PresetLoad(false, 1, true, 1));
        }
    }

    @Test
    void load_unreadablePreset_savesNothing() {
        PresetService failing = service(preset -> {
            throw new InvalidArchiveException(ArchiveRefusal.FILE_NOT_FOUND.with("broken"));
        });

        assertThatThrownBy(() -> failing.load(PRESET)).isInstanceOf(InvalidArchiveException.class);
        assertThat(sources.findAll()).isEmpty();
        assertThat(settings.find()).isEmpty();
        assertThat(criteria.findActive()).isEmpty();
        assertThat(companies.findAll()).isEmpty();
    }
}
