package io.github.akolpako.jobscrawler.adapter.out.mongo.archive;

import static org.assertj.core.api.Assertions.assertThat;

import io.github.akolpako.jobscrawler.application.port.out.config.ConfigArchive;
import io.github.akolpako.jobscrawler.domain.company.Company;
import io.github.akolpako.jobscrawler.domain.company.Company.InterviewStyle;
import io.github.akolpako.jobscrawler.domain.company.Company.RedFlag;
import io.github.akolpako.jobscrawler.domain.config.Schedule;
import io.github.akolpako.jobscrawler.domain.config.SourceLocation;
import io.github.akolpako.jobscrawler.domain.evaluation.Criteria.HardRule;
import io.github.akolpako.jobscrawler.domain.evaluation.Criteria.Rule;
import io.github.akolpako.jobscrawler.domain.fixture.CompanyFixture;
import io.github.akolpako.jobscrawler.domain.fixture.CriteriaFixture;
import io.github.akolpako.jobscrawler.domain.fixture.SettingsFixture;
import io.github.akolpako.jobscrawler.domain.fixture.SourceConfigFixture;
import io.github.akolpako.jobscrawler.domain.shared.MainLanguage;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.data.mongodb.core.convert.MappingMongoConverter;
import org.springframework.data.mongodb.core.convert.MongoCustomConversions;
import org.springframework.data.mongodb.core.convert.NoOpDbRefResolver;
import org.springframework.data.mongodb.core.mapping.MongoMappingContext;

class JsonlConfigArchiveWriterTest {

    private static final Path EXAMPLE_PRESET = Path.of("presets/example");
    private static final Instant EXPORTED_AT = Instant.parse("2026-11-19T10:00:00Z");
    private static final Company TARGET = CompanyFixture.create()
            .unsaved()
            .withName("Example Post")
            .withAliases("Muster Post")
            .withTarget("Bern", "https://example.org/jobs")
            .withRedFlags(new RedFlag("Cutting 40 jobs", "https://example.org/news", YearMonth.of(2026, 9)))
            .withRating(3.9, 412, "kununu")
            .withReapplyAfter(LocalDate.of(2027, 3, 1))
            .build();
    private static final Company WATCHED = CompanyFixture.create()
            .unsaved()
            .withName("Example Search")
            .withWatch()
            .withInterviewStyle(InterviewStyle.LEETCODE)
            .withBlocked("Not now")
            .build();
    private static final ConfigArchive ARCHIVE = new ConfigArchive(
            List.of(
                    SourceConfigFixture.create()
                            .withId("jobsch")
                            .withKeywords("java", "spring boot")
                            .build(),
                    SourceConfigFixture.create()
                            .withId("linkedin")
                            .withKeywords("Java")
                            .withLocations(SourceLocation.of("Switzerland"), new SourceLocation("Bern", "place-bern"))
                            .withRequestsPerDay(150)
                            .build()),
            SettingsFixture.create()
                    .withCompanySuffixes("AG", "(Schweiz)")
                    .withReevaluateDays(30)
                    .withSchedule(new Schedule(true, "0 0 7 * * *", "Europe/Zurich"))
                    .build(),
            CriteriaFixture.create()
                    .withHardRules(
                            new HardRule("office", "Office", "5 days", "Not stated", "Up to 3 days"),
                            new HardRule("client", "Client", null, "Agency without client", null))
                    .withPlus(new Rule(1, "Lead scope", 2, null))
                    .withMinus(new Rule(1, "Consulting", -3, "Consulting"))
                    .withNotes("Be strict.")
                    .build(),
            List.of(TARGET, WATCHED));

    private final JsonlConfigArchiveWriter writer = new JsonlConfigArchiveWriter(converter());
    private final JsonlConfigArchiveReader reader = new JsonlConfigArchiveReader(converter());

    @TempDir
    private Path directory;

    @Test
    void write_fullArchive_readsBackEqual() {
        Map<String, String> files = writer.write(ARCHIVE, 4, EXPORTED_AT);

        assertThat(reader.read(unpacked(files))).isEqualTo(ARCHIVE);
    }

    @Test
    void write_withoutCriteriaAndCompanies_readsBackEqual() {
        ConfigArchive bare = new ConfigArchive(ARCHIVE.sources(), ARCHIVE.settings(), null, List.of());

        Map<String, String> files = writer.write(bare, 4, EXPORTED_AT);

        assertThat(reader.read(unpacked(files))).isEqualTo(bare);
    }

    @Test
    void write_withoutCriteriaAndCompanies_leavesOutTheirFiles() {
        ConfigArchive bare = new ConfigArchive(ARCHIVE.sources(), ARCHIVE.settings(), null, List.of());

        Map<String, String> files = writer.write(bare, 4, EXPORTED_AT);

        assertThat(files).containsOnlyKeys("manifest.json", "sources.jsonl", "settings.jsonl");
    }

    @Test
    void write_fullArchive_countsDocumentsInManifest() {
        Map<String, String> files = writer.write(ARCHIVE, 4, EXPORTED_AT);

        assertThat(files.get("manifest.json")).isEqualToIgnoringWhitespace("""
                {"schemaVersion": 4, "scope": "config", "exportedAt": "2026-11-19T10:00:00Z",
                 "counts": {"sources": 2, "settings": 1, "criteria": 1, "companies": 2}}""");
    }

    @Test
    void write_fullArchive_writesSourceAsStoredWithoutClassAndVersion() {
        Map<String, String> files = writer.write(ARCHIVE, 4, EXPORTED_AT);

        assertThat(files.get("sources.jsonl")).startsWith("""
                {"_id": "jobsch", "enabled": true, "keywords": ["java", "spring boot"], "locations": [], \
                "limits": {""");
    }

    @Test
    void write_settingsInGerman_writesTheLanguage() {
        ConfigArchive german = new ConfigArchive(
                ARCHIVE.sources(),
                SettingsFixture.create().withLanguage(MainLanguage.DE).build(),
                null,
                List.of());

        Map<String, String> files = writer.write(german, 4, EXPORTED_AT);

        assertThat(files.get("settings.jsonl")).contains("\"language\": \"de\"");
    }

    @Test
    void write_companies_leavesOutIdNameKeyAndBriefs() {
        Map<String, String> files = writer.write(ARCHIVE, 4, EXPORTED_AT);

        assertThat(files.get("companies.jsonl")).doesNotContain("_id", "nameKey", "brief", "_class", "version");
    }

    @Test
    void write_examplePreset_readsBackEqual() {
        ConfigArchive preset = reader.read(EXAMPLE_PRESET);

        Map<String, String> files = writer.write(preset, 4, EXPORTED_AT);

        assertThat(reader.read(unpacked(files))).isEqualTo(preset);
    }

    private Path unpacked(Map<String, String> files) {
        files.forEach((name, content) -> {
            try {
                Files.writeString(directory.resolve(name), content);
            } catch (IOException e) {
                throw new UncheckedIOException(e);
            }
        });
        return directory;
    }

    private static MappingMongoConverter converter() {
        MongoCustomConversions conversions = new MongoCustomConversions(List.of());
        MongoMappingContext context = new MongoMappingContext();
        context.setSimpleTypeHolder(conversions.getSimpleTypeHolder());
        MappingMongoConverter converter = new MappingMongoConverter(NoOpDbRefResolver.INSTANCE, context);
        converter.setCustomConversions(conversions);
        converter.afterPropertiesSet();
        return converter;
    }
}
