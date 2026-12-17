package io.github.akolpako.jobscrawler.adapter.out.mongo.archive;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.groups.Tuple.tuple;

import io.github.akolpako.jobscrawler.application.port.out.config.ConfigArchive;
import io.github.akolpako.jobscrawler.application.port.out.config.InvalidArchiveException;
import io.github.akolpako.jobscrawler.domain.company.Company.InterviewStyle;
import io.github.akolpako.jobscrawler.domain.config.Settings;
import io.github.akolpako.jobscrawler.domain.config.SourceConfig;
import io.github.akolpako.jobscrawler.domain.config.SourceLimits;
import io.github.akolpako.jobscrawler.domain.config.SourceLocation;
import io.github.akolpako.jobscrawler.domain.evaluation.Criteria;
import io.github.akolpako.jobscrawler.domain.evaluation.Criteria.HardRule;
import io.github.akolpako.jobscrawler.domain.evaluation.Criteria.Rule;
import io.github.akolpako.jobscrawler.domain.fixture.CompanyFixture;
import io.github.akolpako.jobscrawler.domain.fixture.CriteriaFixture;
import io.github.akolpako.jobscrawler.domain.fixture.SourceConfigFixture;
import io.github.akolpako.jobscrawler.domain.shared.MainLanguage;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.data.mongodb.core.convert.MappingMongoConverter;
import org.springframework.data.mongodb.core.convert.MongoCustomConversions;
import org.springframework.data.mongodb.core.convert.NoOpDbRefResolver;
import org.springframework.data.mongodb.core.mapping.MongoMappingContext;

class JsonlConfigArchiveReaderTest {

    private static final Path EXAMPLE_PRESET = Path.of("presets/example");
    private static final String MANIFEST = """
            {"schemaVersion": 1, "scope": "config", "counts": {"sources": 1, "settings": 1}}""";
    private static final String SOURCE = """
            {"_id": "jobsch", "enabled": true, "keywords": ["java"], "locations": [], \
            "limits": {"pagesPerQuery": 30, "textsPerRun": 100, "pauseMs": 1000}}""";
    private static final String SETTINGS = """
            {"_id": "settings", "titleRules": {"pass": ["java"], "fail": ["junior"], "overrides": []}, \
            "companySuffixes": ["AG", "GmbH"], "reevaluateDays": 30}""";
    private static final String CRITERIA = """
            {"hardRules": [{"key": "level", "label": "Level", "fail": "Junior", "pass": "Senior"}, \
            {"key": "office", "label": "Office", "unclear": "Office days not stated"}], \
            "plus": [{"n": 1, "text": "Lead scope", "weight": 2}], \
            "minus": [{"n": 1, "text": "Consulting", "weight": -3}, {"n": 2, "text": "Red flag", "weight": -2, \
            "label": "Company red flag"}], "notes": "Be strict."}""";

    private final JsonlConfigArchiveReader reader = new JsonlConfigArchiveReader(converter());

    @TempDir
    private Path directory;

    @Test
    void read_examplePreset_returnsAllSources() {
        ConfigArchive archive = reader.read(EXAMPLE_PRESET);

        assertThat(archive.sources())
                .extracting(SourceConfig::id)
                .containsExactly("jobsch", "linkedin", "swissdevjobs");
    }

    @Test
    void read_examplePreset_readsLocationsNotLinked() {
        ConfigArchive archive = reader.read(EXAMPLE_PRESET);

        assertThat(archive.sources())
                .filteredOn(source -> source.id().equals("linkedin"))
                .singleElement()
                .extracting(SourceConfig::locations)
                .isEqualTo(List.of(SourceLocation.of("Switzerland")));
    }

    @Test
    void read_linkedLocation_keepsItsPlace() throws IOException {
        writeArchive(
                MANIFEST,
                SOURCE.replace(
                        "\"locations\": []",
                        "\"locations\": [\"Bern\", {\"query\": \"Switzerland\", \"placeId\": \"place-ch\"}]"),
                SETTINGS);

        ConfigArchive archive = reader.read(directory);

        assertThat(archive.sources())
                .singleElement()
                .extracting(SourceConfig::locations)
                .isEqualTo(List.of(SourceLocation.of("Bern"), new SourceLocation("Switzerland", "place-ch")));
    }

    @Test
    void read_examplePreset_returnsTitleRules() {
        ConfigArchive archive = reader.read(EXAMPLE_PRESET);

        assertThat(archive.settings().titleRules().overrides()).containsExactly("java");
    }

    @ParameterizedTest
    @ValueSource(
            strings = {
                "Analyste Développeur Triple'A",
                "SW-INGENIEUR FÜR MODELLGETRIEBENE ENTWICKLUNG",
                "Teach Lead (h/f/x)",
                "Software Engineer mit DevOps-Mindset",
                "Entwickler Cloud Plattform mit Security Fokus (m/w/d)",
                "Compliance Data & Automation Engineer",
                "Senior Java DevOps Engineer (a) (80-100%)"
            })
    void read_examplePreset_titleRulesPassDeveloperTitle(String title) {
        ConfigArchive archive = reader.read(EXAMPLE_PRESET);

        assertThat(archive.settings().titleRules().passes(title)).isTrue();
    }

    @ParameterizedTest
    @ValueSource(
            strings = {
                "Senior DevOps Engineer Application Integration (w/m/d)",
                "DevOps & Site Reliability Engineering Consultant",
                "IT Security Engineer",
                "Security Architecture / Zero Trust – Consultant / Manager 80-100%",
                "B1 EASA Licensed Aircraft Engineer Airbus",
                "B2 EASA Licensed Avionics Engineer Boeing",
                "Quality Assurance Engineer (all genders)",
                "Manufacturing Engineer (all genders)",
                "Senior Electronics Engineer & Team Lead",
                "PLC-Engineer (a) für Modernisierungsprojekte",
                "Radiation Protection Physicist / Engineer",
                "Senior Materials & Processes Engineer (all genders)",
                "Automation Engineer Assembly / Labelling (m/f/d)",
                "Solution Architect (gn) ServiceNow ITSM / ITOM / ITAM",
                "Outsystems Developer",
                "M365 Collaboration engineer"
            })
    void read_examplePreset_titleRulesRejectNonSoftwareTitle(String title) {
        ConfigArchive archive = reader.read(EXAMPLE_PRESET);

        assertThat(archive.settings().titleRules().passes(title)).isFalse();
    }

    @Test
    void read_examplePreset_returnsWeightsOfPlusesAndMinuses() {
        ConfigArchive archive = reader.read(EXAMPLE_PRESET);

        assertThat(archive.criteria())
                .isNotNull()
                .extracting(
                        criteria -> criteria.plus().stream().map(Rule::weight).toList(),
                        criteria -> criteria.minus().stream().map(Rule::weight).toList())
                .containsExactly(List.of(2, 3, 1, 1, 2), List.of(-2, -3, -1, -2, -2));
    }

    @Test
    void read_examplePreset_returnsHardRules() {
        ConfigArchive archive = reader.read(EXAMPLE_PRESET);

        assertThat(archive.criteria())
                .isNotNull()
                .extracting(criteria ->
                        criteria.hardRules().stream().map(HardRule::key).toList())
                .isEqualTo(List.of("role", "level", "country", "office", "language", "employment", "domain", "client"));
    }

    @Test
    void read_examplePreset_hasNoCompanies() {
        ConfigArchive archive = reader.read(EXAMPLE_PRESET);

        assertThat(archive.companies()).isEmpty();
    }

    @Test
    void read_examplePreset_returnsSuffixesAndReevaluation() {
        ConfigArchive archive = reader.read(EXAMPLE_PRESET);

        assertThat(archive.settings())
                .returns(List.of("AG", "SA", "GmbH", "Ltd", "Inc", "(Schweiz)"), Settings::companySuffixes)
                .returns(60, Settings::reevaluateDays)
                .returns(MainLanguage.EN, Settings::language);
    }

    @Test
    void read_settingsWithoutSuffixesAndReevaluation_fillsDefaults() throws IOException {
        writeArchive(MANIFEST, SOURCE, """
                {"_id": "settings", "titleRules": {"pass": ["java"], "fail": [], "overrides": []}}""");

        ConfigArchive archive = reader.read(directory);

        assertThat(archive.settings())
                .returns(List.of("AG", "SA", "GmbH", "Ltd", "Inc", "(Schweiz)"), Settings::companySuffixes)
                .returns(60, Settings::reevaluateDays)
                .returns(MainLanguage.EN, Settings::language);
    }

    @Test
    void read_settingsWithLanguage_readsIt() throws IOException {
        writeArchive(MANIFEST, SOURCE, """
                {"_id": "settings", "titleRules": {"pass": ["java"], "fail": [], "overrides": []}, "language": "de"}""");

        assertThat(reader.read(directory).settings().language()).isEqualTo(MainLanguage.DE);
    }

    @ParameterizedTest
    @ValueSource(strings = {"fr", "EN "})
    void read_unknownLanguage_isRejectedWithLine(String language) throws IOException {
        writeArchive(MANIFEST, SOURCE, """
                {"_id": "settings", "titleRules": {"pass": ["java"], "fail": [], "overrides": []}, "language": "%s"}""".formatted(language));

        assertThatThrownBy(() -> reader.read(directory))
                .isInstanceOf(InvalidArchiveException.class)
                .hasMessageContaining(
                        "settings.jsonl line 1: Unknown language '" + language + "', use one of: en, ru, de");
    }

    @Test
    void read_criteriaWithoutVersion_returnsHardRulesAndWeightedRules() throws IOException {
        writeArchive(withCount(MANIFEST, "criteria", 1), SOURCE, SETTINGS);
        writeFile("criteria.jsonl", CRITERIA);

        ConfigArchive archive = reader.read(directory);

        assertThat(archive.criteria())
                .isEqualTo(CriteriaFixture.create()
                        .withHardRules(
                                new HardRule("level", "Level", "Junior", null, "Senior"),
                                new HardRule("office", "Office", null, "Office days not stated", null))
                        .withPlus(new Rule(1, "Lead scope", 2))
                        .withMinus(new Rule(1, "Consulting", -3), new Rule(2, "Red flag", -2, "Company red flag"))
                        .withNotes("Be strict.")
                        .build());
    }

    @Test
    void read_criteriaBeforeHardRules_isRejectedWithLine() throws IOException {
        writeArchive(withCount(MANIFEST, "criteria", 1), SOURCE, SETTINGS);
        writeFile("criteria.jsonl", """
                {"flagMinus": 2, "redFlagMinus": 3, \
                "hardFilters": [{"key": "level", "pass": "Senior", "fail": "Junior"}], "flags": [], \
                "plus": [{"n": 1, "text": "Lead scope", "weight": 1}], \
                "minus": [{"n": 1, "text": "Consulting", "weight": -1}], "notes": ""}""");

        assertThatThrownBy(() -> reader.read(directory))
                .isInstanceOf(InvalidArchiveException.class)
                .hasMessageContaining("criteria.jsonl line 1")
                .hasMessageContaining("has no hardRules");
    }

    @Test
    void read_criteriaWithVersionAndDate_ignoresThem() throws IOException {
        writeArchive(withCount(MANIFEST, "criteria", 1), SOURCE, SETTINGS);
        writeFile(
                "criteria.jsonl",
                CRITERIA.replace(
                        "{\"hardRules\"",
                        "{\"_id\": 7, \"createdAt\": {\"$date\": \"2026-11-14T10:00:00Z\"}, \"hardRules\""));

        ConfigArchive archive = reader.read(directory);

        assertThat(archive.criteria()).isNotNull().extracting(Criteria::notes).isEqualTo("Be strict.");
    }

    @Test
    void read_noCriteria_returnsNone() throws IOException {
        writeArchive(MANIFEST, SOURCE, SETTINGS);

        ConfigArchive archive = reader.read(directory);

        assertThat(archive.criteria()).isNull();
    }

    @Test
    void read_twoCriteria_isRejected() throws IOException {
        writeArchive(withCount(MANIFEST, "criteria", 2), SOURCE, SETTINGS);
        writeFile("criteria.jsonl", CRITERIA + "\n" + CRITERIA);

        assertThatThrownBy(() -> reader.read(directory))
                .isInstanceOf(InvalidArchiveException.class)
                .hasMessageContaining("criteria.jsonl must hold at most one document, the active version, found 2");
    }

    @Test
    void read_invalidCriteria_isRejectedWithLine() throws IOException {
        writeArchive(withCount(MANIFEST, "criteria", 1), SOURCE, SETTINGS);
        writeFile("criteria.jsonl", CRITERIA.replace("\"weight\": -3", "\"weight\": 3"));

        assertThatThrownBy(() -> reader.read(directory))
                .isInstanceOf(InvalidArchiveException.class)
                .hasMessageContaining("criteria.jsonl line 1: Minus 1 has a positive weight 3");
    }

    @Test
    void read_company_dropsIdAndBrief() throws IOException {
        writeArchive(withCount(MANIFEST, "companies", 1), SOURCE, SETTINGS);
        writeFile("companies.jsonl", """
                {"_id": {"$oid": "0123456789abcdef01234567"}, "name": "Example Post", "aliases": ["Muster Post"], \
                "watch": {"until": "2026-12-31", "reason": "LeetCode interviews"}, "interviewStyle": "leetcode", \
                "target": {"city": "Bern"}, "brief": {"short": {"text": "## Summary", "checkedAt": "2026-11-13"}}}""");

        ConfigArchive archive = reader.read(directory);

        assertThat(archive.companies())
                .containsExactly(CompanyFixture.create()
                        .unsaved()
                        .withName("Example Post")
                        .withAliases("Muster Post")
                        .withWatch()
                        .withTarget("Bern", null)
                        .withInterviewStyle(InterviewStyle.LEETCODE)
                        .build());
    }

    @ParameterizedTest
    @CsvSource(delimiter = '|', textBlock = """
            {"name": "Example AG"}  | {"name": "Example GmbH"}                    | company 'Example GmbH' is known as 'Example AG' already: [Example GmbH]
            {"name": "Example AG"}  | {"name": "Other", "aliases": ["example"]}   | company 'Other' is known as 'Example AG' already: [example]
            {"name": "Example", "aliases": ["Muster Post"]} | {"name": "Muster Post AG"} | company 'Muster Post AG' is known as 'Example' already: [Muster Post AG]
            """)
    void read_sameCompanyTwice_isRejected(String first, String second, String message) throws IOException {
        writeArchive(withCount(MANIFEST, "companies", 2), SOURCE, SETTINGS);
        writeFile("companies.jsonl", first + "\n" + second);

        assertThatThrownBy(() -> reader.read(directory))
                .isInstanceOf(InvalidArchiveException.class)
                .hasMessageContaining(message);
    }

    @Test
    void read_companyWithBlankName_isRejectedWithLine() throws IOException {
        writeArchive(withCount(MANIFEST, "companies", 1), SOURCE, SETTINGS);
        writeFile("companies.jsonl", """
                {"name": " "}""");

        assertThatThrownBy(() -> reader.read(directory))
                .isInstanceOf(InvalidArchiveException.class)
                .hasMessageContaining("companies.jsonl line 1: name must not be blank");
    }

    @Test
    void read_limitsWithoutIntervalAndBudget_fillsDefaults() throws IOException {
        writeArchive(MANIFEST, SOURCE, SETTINGS);

        ConfigArchive archive = reader.read(directory);

        assertThat(archive.sources())
                .containsExactly(SourceConfigFixture.create()
                        .withMinIntervalMinutes(SourceLimits.DEFAULT_MIN_INTERVAL_MINUTES)
                        .withRequestsPerDay(SourceLimits.DEFAULT_REQUESTS_PER_DAY)
                        .build());
    }

    @Test
    void read_minIntervalGiven_mapsIt() throws IOException {
        writeArchive(
                MANIFEST,
                SOURCE.replace("\"pauseMs\": 1000", "\"pauseMs\": 1000, \"minIntervalMinutes\": 360"),
                SETTINGS);

        ConfigArchive archive = reader.read(directory);

        assertThat(archive.sources())
                .singleElement()
                .extracting(source -> source.limits().minIntervalMinutes())
                .isEqualTo(360);
    }

    @Test
    void read_requestsPerDayGiven_mapsIt() throws IOException {
        writeArchive(
                MANIFEST, SOURCE.replace("\"pauseMs\": 1000", "\"pauseMs\": 1000, \"requestsPerDay\": 400"), SETTINGS);

        ConfigArchive archive = reader.read(directory);

        assertThat(archive.sources())
                .singleElement()
                .extracting(source -> source.limits().requestsPerDay())
                .isEqualTo(400);
    }

    @Test
    void read_sourceWithoutCardCheck_readsItOff() throws IOException {
        writeArchive(MANIFEST, SOURCE, SETTINGS);

        ConfigArchive archive = reader.read(directory);

        assertThat(archive.sources())
                .singleElement()
                .extracting(SourceConfig::cardCheck)
                .isEqualTo(false);
    }

    @Test
    void read_cardCheckGiven_mapsIt() throws IOException {
        writeArchive(MANIFEST, SOURCE.replace("\"enabled\": true", "\"enabled\": true, \"cardCheck\": true"), SETTINGS);

        ConfigArchive archive = reader.read(directory);

        assertThat(archive.sources())
                .singleElement()
                .extracting(SourceConfig::cardCheck)
                .isEqualTo(true);
    }

    @Test
    void read_examplePreset_checksNoCards() {
        ConfigArchive archive = reader.read(EXAMPLE_PRESET);

        assertThat(archive.sources()).extracting(SourceConfig::cardCheck).containsOnly(false);
    }

    @Test
    void read_examplePreset_givesEverySourceItsDailyBudget() {
        ConfigArchive archive = reader.read(EXAMPLE_PRESET);

        assertThat(archive.sources())
                .extracting(SourceConfig::id, source -> source.limits().requestsPerDay())
                .containsExactly(tuple("jobsch", 400), tuple("linkedin", 80), tuple("swissdevjobs", 200));
    }

    @Test
    void read_examplePreset_holdsLinkedInOffLonger() {
        ConfigArchive archive = reader.read(EXAMPLE_PRESET);

        assertThat(archive.sources())
                .extracting(SourceConfig::id, source -> source.limits().minIntervalMinutes())
                .containsExactly(tuple("jobsch", 60), tuple("linkedin", 360), tuple("swissdevjobs", 60));
    }

    @Test
    void read_blankLines_areSkipped() throws IOException {
        writeArchive(MANIFEST, "\n" + SOURCE + "\n\n", SETTINGS + "\n");

        ConfigArchive archive = reader.read(directory);

        assertThat(archive.sources()).hasSize(1);
    }

    @Test
    void read_missingDirectory_isRejected() {
        assertThatThrownBy(() -> reader.read(directory.resolve("absent")))
                .isInstanceOf(InvalidArchiveException.class)
                .hasMessageContaining("Archive directory not found");
    }

    @Test
    void read_unknownCollectionFile_isRejected() throws IOException {
        writeArchive(MANIFEST, SOURCE, SETTINGS);
        Files.writeString(directory.resolve("vacancies.jsonl"), "{}");

        assertThatThrownBy(() -> reader.read(directory))
                .isInstanceOf(InvalidArchiveException.class)
                .hasMessageContaining("unsupported collections [vacancies]");
    }

    @ParameterizedTest
    @CsvSource(delimiter = '|', textBlock = """
            {"schemaVersion": 12, "scope": "config", "counts": {"sources": 1, "settings": 1}} | is newer than this server's 11
            {"schemaVersion": 0, "scope": "config", "counts": {"sources": 1, "settings": 1}}  | schemaVersion must be a positive integer
            {"scope": "config", "counts": {"sources": 1, "settings": 1}}                      | schemaVersion must be a positive integer
            {"schemaVersion": 1, "scope": "full", "counts": {"sources": 1, "settings": 1}}    | got full
            {"schemaVersion": 1, "scope": "config"}                                           | counts must be an object
            {"schemaVersion": 1, "scope": "config", "counts": {"sources": 2, "settings": 1}}  | holds 1 documents, the manifest counts 2
            {"schemaVersion": 1, "scope": "config", "counts": {"sources": 1, "settings": 1, "vacancies": 0}} | unsupported collections [vacancies]
            {"schemaVersion": 1, "scope": "config", "counts": {"sources": -1, "settings": 1}} | count of sources must be a non-negative integer
            not json                                                                          | not valid Extended JSON
            """)
    void read_badManifest_isRejected(String manifest, String message) throws IOException {
        writeArchive(manifest, SOURCE, SETTINGS);

        assertThatThrownBy(() -> reader.read(directory))
                .isInstanceOf(InvalidArchiveException.class)
                .hasMessageContaining(message);
    }

    @ParameterizedTest
    @CsvSource(delimiter = '|', textBlock = """
            {"_id": "jobsch", "enabled": true, "keywords": [" "], "limits": {"pagesPerQuery": 1, "textsPerRun": 1, "pauseMs": 0}}             | sources.jsonl line 2: keywords[] must not be blank
            {"_id": "jobsch", "enabled": true, "keywords": [], "limits": {"pagesPerQuery": 0, "textsPerRun": 1, "pauseMs": 0}}                | sources.jsonl line 2: pagesPerQuery and textsPerRun must be positive
            {"_id": "linkedin", "enabled": true, "queries": [{"keywords": "java"}], "limits": {"pagesPerQuery": 1, "textsPerRun": 1, "pauseMs": 0}} | sources.jsonl line 2: Source linkedin has no keywords
            {"_id": "linkedin", "enabled": true, "keywords": [                                                                                 | sources.jsonl line 2: not valid Extended JSON
            """)
    void read_badSecondSource_isRejectedWithLine(String secondSource, String message) throws IOException {
        writeArchive(MANIFEST.replace("\"sources\": 1", "\"sources\": 2"), SOURCE + "\n" + secondSource, SETTINGS);

        assertThatThrownBy(() -> reader.read(directory))
                .isInstanceOf(InvalidArchiveException.class)
                .hasMessageContaining(message);
    }

    @Test
    void read_duplicateSourceId_isRejected() throws IOException {
        writeArchive(MANIFEST.replace("\"sources\": 1", "\"sources\": 2"), SOURCE + "\n" + SOURCE, SETTINGS);

        assertThatThrownBy(() -> reader.read(directory))
                .isInstanceOf(InvalidArchiveException.class)
                .hasMessageContaining("source 'jobsch' appears more than once");
    }

    @Test
    void read_invalidTitleWord_isRejectedWithLine() throws IOException {
        writeArchive(MANIFEST, SOURCE, """
                {"_id": "settings", "titleRules": {"pass": ["ja*va"], "fail": [], "overrides": []}}""");

        assertThatThrownBy(() -> reader.read(directory))
                .isInstanceOf(InvalidArchiveException.class)
                .hasMessageContaining("settings.jsonl line 1: Invalid word in pass: 'ja*va'");
    }

    @Test
    void read_noSettings_isRejected() throws IOException {
        writeArchive(MANIFEST.replace("\"settings\": 1", "\"settings\": 0"), SOURCE, "");

        assertThatThrownBy(() -> reader.read(directory))
                .isInstanceOf(InvalidArchiveException.class)
                .hasMessageContaining("settings.jsonl must hold exactly one document, found 0");
    }

    private void writeArchive(String manifest, String sources, String settings) throws IOException {
        Files.writeString(directory.resolve("manifest.json"), manifest);
        Files.writeString(directory.resolve("sources.jsonl"), sources);
        Files.writeString(directory.resolve("settings.jsonl"), settings);
    }

    private void writeFile(String name, String content) throws IOException {
        Files.writeString(directory.resolve(name), content);
    }

    private static String withCount(String manifest, String collection, int count) {
        return manifest.replace("\"settings\": 1}", "\"settings\": 1, \"" + collection + "\": " + count + "}");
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
