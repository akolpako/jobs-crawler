package io.github.akolpako.jobscrawler.application.config;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import io.github.akolpako.jobscrawler.application.fake.FakeCompanyRepository;
import io.github.akolpako.jobscrawler.application.fake.FakeCriteriaRepository;
import io.github.akolpako.jobscrawler.application.fake.FakeSchemaStore;
import io.github.akolpako.jobscrawler.application.fake.FakeSettingsRepository;
import io.github.akolpako.jobscrawler.application.fake.FakeSourceConfigRepository;
import io.github.akolpako.jobscrawler.application.port.in.config.ConfigExport;
import io.github.akolpako.jobscrawler.application.port.in.shared.SettingsNotConfiguredException;
import io.github.akolpako.jobscrawler.application.port.out.config.ConfigArchive;
import io.github.akolpako.jobscrawler.application.port.out.config.ConfigArchiveWriter;
import io.github.akolpako.jobscrawler.domain.company.Company.Brief;
import io.github.akolpako.jobscrawler.domain.company.Company.Briefs;
import io.github.akolpako.jobscrawler.domain.config.Settings;
import io.github.akolpako.jobscrawler.domain.evaluation.Criteria;
import io.github.akolpako.jobscrawler.domain.evaluation.CriteriaVersion;
import io.github.akolpako.jobscrawler.domain.fixture.CompanyFixture;
import io.github.akolpako.jobscrawler.domain.fixture.CriteriaFixture;
import io.github.akolpako.jobscrawler.domain.fixture.SettingsFixture;
import io.github.akolpako.jobscrawler.domain.fixture.SourceConfigFixture;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

class ExportServiceTest {

    private static final Instant NOW = Instant.parse("2026-11-19T10:00:00Z");
    private static final Settings SETTINGS =
            SettingsFixture.create().withCompanySuffixes("AG").build();
    private static final Criteria CRITERIA =
            CriteriaFixture.create().withNotes("Be strict.").build();
    private static final int DATABASE_SCHEMA = 3;

    private final FakeSourceConfigRepository sources = new FakeSourceConfigRepository();
    private final FakeSettingsRepository settings = new FakeSettingsRepository();
    private final FakeCriteriaRepository criteria = new FakeCriteriaRepository();
    private final FakeCompanyRepository companies = new FakeCompanyRepository();
    private final List<ConfigArchive> written = new ArrayList<>();
    private final List<Integer> writtenSchemaVersions = new ArrayList<>();
    private final ConfigArchiveWriter writer = (archive, schemaVersion, exportedAt) -> {
        written.add(archive);
        writtenSchemaVersions.add(schemaVersion);
        return new LinkedHashMap<>(Map.of("manifest.json", "{}"));
    };
    private final ExportService service = new ExportService(
            new ConfigStores(sources, settings, criteria, companies),
            new FakeSchemaStore(DATABASE_SCHEMA),
            writer,
            Clock.fixed(NOW, ZoneOffset.UTC));

    @Test
    void exportConfig_storedSettings_writesThemWithoutVersion() {
        settings.save(SETTINGS);

        service.exportConfig();

        assertThat(written).singleElement().extracting(ConfigArchive::settings).isEqualTo(SETTINGS.withVersion(null));
    }

    @Test
    void exportConfig_storedSources_writesThemByIdWithoutVersion() {
        settings.save(SETTINGS);
        sources.save(SourceConfigFixture.create().withId("swissdevjobs").build());
        sources.save(SourceConfigFixture.create()
                .withId("jobsch")
                .withKeywords("java")
                .build());

        service.exportConfig();

        assertThat(written.getFirst().sources())
                .containsExactly(
                        SourceConfigFixture.create()
                                .withId("jobsch")
                                .withKeywords("java")
                                .build()
                                .withVersion(null),
                        SourceConfigFixture.create()
                                .withId("swissdevjobs")
                                .build()
                                .withVersion(null));
    }

    @Test
    void exportConfig_severalVersions_writesActiveCriteria() {
        settings.save(SETTINGS);
        criteria.insert(new CriteriaVersion(1, NOW, CriteriaFixture.create().build()));
        criteria.insert(new CriteriaVersion(2, NOW, CRITERIA));

        service.exportConfig();

        assertThat(written.getFirst().criteria()).isEqualTo(CRITERIA);
    }

    @Test
    void exportConfig_noCriteria_writesNone() {
        settings.save(SETTINGS);

        service.exportConfig();

        assertThat(written.getFirst().criteria()).isNull();
    }

    @Test
    void exportConfig_companyWithBrief_writesItWithoutIdBriefAndVersion() {
        settings.save(SETTINGS);
        companies.insert(CompanyFixture.create()
                .unsaved()
                .withName("Example Post")
                .withAliases("Muster Post")
                .withTarget("Bern", null)
                .withBrief(new Briefs(new Brief("## Summary", LocalDate.of(2026, 11, 14)), null))
                .build());

        service.exportConfig();

        assertThat(written.getFirst().companies())
                .containsExactly(CompanyFixture.create()
                        .unsaved()
                        .withName("Example Post")
                        .withAliases("Muster Post")
                        .withTarget("Bern", null)
                        .build());
    }

    @Test
    void exportConfig_configured_returnsFilesOfWriterAndTime() {
        settings.save(SETTINGS);

        ConfigExport export = service.exportConfig();

        assertThat(export).isEqualTo(new ConfigExport(NOW, new LinkedHashMap<>(Map.of("manifest.json", "{}"))));
    }

    @Test
    void exportConfig_configured_writesSchemaVersionOfDatabase() {
        settings.save(SETTINGS);

        service.exportConfig();

        assertThat(writtenSchemaVersions).containsExactly(3);
    }

    @Test
    void exportConfig_noSettings_throws() {
        assertThatThrownBy(service::exportConfig).isInstanceOf(SettingsNotConfiguredException.class);
    }
}
