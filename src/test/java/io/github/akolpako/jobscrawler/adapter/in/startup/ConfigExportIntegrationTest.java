package io.github.akolpako.jobscrawler.adapter.in.startup;

import static org.assertj.core.api.Assertions.assertThat;

import io.github.akolpako.jobscrawler.EmbeddedMongoConfiguration;
import io.github.akolpako.jobscrawler.application.port.in.config.ExportConfigUseCase;
import io.github.akolpako.jobscrawler.application.port.in.config.LoadPresetUseCase;
import io.github.akolpako.jobscrawler.application.port.in.config.MigrateSchemaUseCase;
import io.github.akolpako.jobscrawler.application.port.out.company.CompanyRepository;
import io.github.akolpako.jobscrawler.application.port.out.config.ConfigArchiveReader;
import io.github.akolpako.jobscrawler.domain.company.Company.Brief;
import io.github.akolpako.jobscrawler.domain.company.Company.Briefs;
import io.github.akolpako.jobscrawler.domain.fixture.CompanyFixture;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.DefaultApplicationArguments;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.data.mongodb.core.MongoOperations;
import org.springframework.data.mongodb.core.query.Query;

@SpringBootTest(properties = "jobs.preset=presets/example")
@Import(EmbeddedMongoConfiguration.class)
class ConfigExportIntegrationTest {

    private static final Path EXAMPLE_PRESET = Path.of("presets/example");
    private static final String LANGUAGE_EN = "\"language\": \"en\"";
    private static final List<String> CONFIG_COLLECTIONS = List.of("sources", "settings", "criteria", "companies");

    @Autowired
    private MigrateSchemaUseCase migrate;

    @Autowired
    private PresetLoader loader;

    @Autowired
    private LoadPresetUseCase loadPreset;

    @Autowired
    private ExportConfigUseCase exportConfig;

    @Autowired
    private ConfigArchiveReader reader;

    @Autowired
    private CompanyRepository companies;

    @Autowired
    private MongoOperations mongo;

    @TempDir
    private Path exported;

    @BeforeEach
    void migrateAndLoadExamplePresetAsStartupDoes() {
        migrate.migrate();
        loader.run(new DefaultApplicationArguments());
    }

    @Test
    void exportConfig_loadedFromPreset_readsAsThePreset() throws IOException {
        unpack(exportConfig.exportConfig().files());

        assertThat(reader.read(exported)).isEqualTo(reader.read(EXAMPLE_PRESET));
    }

    @Test
    void exportConfig_loadedFromPreset_writesTheLanguageOfThePreset() throws IOException {
        String preset = Files.readString(EXAMPLE_PRESET.resolve("settings.jsonl"));

        assertThat(exportConfig.exportConfig().files().get("settings.jsonl"))
                .contains(LANGUAGE_EN)
                .satisfies(exported -> assertThat(preset).contains(LANGUAGE_EN));
    }

    @Test
    void exportConfig_loadedIntoCleanDatabase_exportsTheSameDocuments() throws IOException {
        companies.insert(CompanyFixture.create()
                .unsaved()
                .withName("Example Post")
                .withAliases("Muster Post")
                .withTarget("Bern", null)
                .withBrief(new Briefs(new Brief("## Summary", LocalDate.of(2026, 11, 14)), null))
                .build());
        Map<String, String> first = exportConfig.exportConfig().files();
        unpack(first);
        CONFIG_COLLECTIONS.forEach(collection -> mongo.remove(new Query(), collection));
        loadPreset.load(exported);

        Map<String, String> second = exportConfig.exportConfig().files();

        assertThat(withoutManifest(second)).isEqualTo(withoutManifest(first)).containsKey("companies.jsonl");
    }

    private void unpack(Map<String, String> files) throws IOException {
        for (Map.Entry<String, String> file : files.entrySet()) {
            Files.writeString(exported.resolve(file.getKey()), file.getValue());
        }
    }

    private static Map<String, String> withoutManifest(Map<String, String> files) {
        Map<String, String> rest = new LinkedHashMap<>(files);
        rest.remove("manifest.json");
        return rest;
    }
}
