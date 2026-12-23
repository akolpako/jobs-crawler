package io.github.akolpako.jobscrawler.adapter.out.mongo.archive;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.entry;

import io.github.akolpako.jobscrawler.adapter.out.mongo.CompanyDocument;
import io.github.akolpako.jobscrawler.adapter.out.mongo.MongoSliceTest;
import io.github.akolpako.jobscrawler.adapter.out.mongo.RunDocument;
import io.github.akolpako.jobscrawler.adapter.out.mongo.SourceConfigDocument;
import io.github.akolpako.jobscrawler.adapter.out.mongo.StoredDocuments;
import io.github.akolpako.jobscrawler.adapter.out.mongo.TownDocument;
import io.github.akolpako.jobscrawler.adapter.out.mongo.TownFileDocument;
import io.github.akolpako.jobscrawler.adapter.out.mongo.repository.MongoCompanyLogoStore;
import io.github.akolpako.jobscrawler.adapter.out.mongo.repository.MongoRequestBudget;
import io.github.akolpako.jobscrawler.adapter.out.mongo.schema.MongoIndexes;
import io.github.akolpako.jobscrawler.adapter.out.mongo.schema.OpenRunIndex;
import io.github.akolpako.jobscrawler.application.config.SchemaSteps;
import io.github.akolpako.jobscrawler.application.port.in.config.ArchiveScope;
import io.github.akolpako.jobscrawler.application.port.out.config.ArchiveManifest;
import io.github.akolpako.jobscrawler.application.port.out.config.ArchivedSwitches;
import io.github.akolpako.jobscrawler.application.port.out.config.InvalidArchiveException;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.stream.IntStream;
import org.bson.Document;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.mongodb.core.MongoOperations;

@MongoSliceTest
class MongoArchiveLoaderTest {

    private static final String LOGO_LINE = "{\"_id\": \"company-1\", \"png\": {\"$binary\": "
            + "{\"base64\": \"iVBORw==\", \"subType\": \"00\"}}, \"version\": {\"$numberLong\": \"3\"}}";
    private static final String TOWN_FILE_LINE = "{\"_id\": \"CH\", \"state\": \"ready\"}";

    @Autowired
    private MongoArchiveLoader loader;

    @Autowired
    private MongoOperations mongo;

    @Autowired
    private StoredDocuments documents;

    @TempDir
    private Path archive;

    @AfterEach
    void dropStaged() {
        loader.discard();
    }

    @Test
    void manifest_fullArchive_readsScopeSchemaAndCounts() throws IOException {
        writeManifest("""
                {"schemaVersion": 8, "scope": "full", "exportedAt": "2026-11-27T10:00:00Z",
                 "counts": {"vacancies": 0, "towns": 120000}}""");

        ArchiveManifest manifest = loader.manifest(archive);

        assertThat(manifest)
                .extracting(ArchiveManifest::scope, ArchiveManifest::schemaVersion, ArchiveManifest::exportedAt)
                .containsExactly(ArchiveScope.FULL, 8, "2026-11-27T10:00:00Z");
        assertThat(manifest.counts()).containsExactly(entry("vacancies", 0L), entry("towns", 120_000L));
    }

    @ParameterizedTest
    @CsvSource(delimiter = '|', textBlock = """
            {"schemaVersion": 8, "scope": "everything", "counts": {}} | manifest.json: scope must be one of 'config', 'full', got everything
            {"schemaVersion": 16, "scope": "full", "counts": {}}      | manifest.json: schemaVersion 16 is newer than this server's 15; update the server
            {"schemaVersion": 8, "scope": "full"}                     | manifest.json: counts must be an object
            """)
    void manifest_badManifest_isRefused(String manifest, String message) throws IOException {
        writeManifest(manifest);

        assertThatThrownBy(() -> loader.manifest(archive))
                .isInstanceOf(InvalidArchiveException.class)
                .hasMessage(message);
    }

    @Test
    void manifest_none_isRefusedAsCutOff() {
        assertThatThrownBy(() -> loader.manifest(archive))
                .isInstanceOf(InvalidArchiveException.class)
                .hasMessage("manifest.json not found: the archive is cut off or not an archive");
    }

    @Test
    void check_validArchive_writesNothing() throws IOException {
        writeFile("company_logos.jsonl", LOGO_LINE);

        loader.check(archive, manifest("company_logos", 1));

        assertThat(mongo.getCollectionNames()).noneMatch(name -> name.startsWith(MongoArchiveLoader.STAGED_PREFIX));
        assertThat(mongo.getCollection(MongoCompanyLogoStore.COLLECTION).countDocuments())
                .isZero();
    }

    @Test
    void check_fileOfUnknownCollection_isRefused() throws IOException {
        writeFile("shedLock.jsonl", "{\"_id\": \"collect\"}");

        assertThatThrownBy(() -> loader.check(archive, manifest("company_logos", 0)))
                .isInstanceOf(InvalidArchiveException.class)
                .hasMessageStartingWith("The archive holds unknown collections [shedLock]");
    }

    @Test
    void check_fileOfCv_isRefused() throws IOException {
        writeFile("cv.jsonl", "{\"_id\": \"cv\"}");

        assertThatThrownBy(() -> loader.check(archive, manifest("company_logos", 0)))
                .isInstanceOf(InvalidArchiveException.class)
                .hasMessageStartingWith("The archive holds unknown collections [cv]");
    }

    @Test
    void check_fileWithMoreDocumentsThanCounted_isRefused() throws IOException {
        writeFile("town_files.jsonl", TOWN_FILE_LINE, "", "{\"_id\": \"DE\"}");

        assertThatThrownBy(() -> loader.check(archive, manifest("town_files", 1)))
                .isInstanceOf(InvalidArchiveException.class)
                .hasMessage("town_files.jsonl holds 2 documents, the manifest counts 1");
    }

    @Test
    void check_countedCollectionWithoutFile_isRefused() {
        assertThatThrownBy(() -> loader.check(archive, manifest("town_files", 1)))
                .isInstanceOf(InvalidArchiveException.class)
                .hasMessage("town_files.jsonl holds 0 documents, the manifest counts 1");
    }

    @ParameterizedTest
    @CsvSource(delimiter = '|', textBlock = """
            {"state": "ready"} | town_files.jsonl line 2: the document has no _id
            {"_id": "DE"       | town_files.jsonl line 2: not valid Extended JSON
            """)
    void check_badLine_isRefusedWithItsNumber(String line, String message) throws IOException {
        writeFile("town_files.jsonl", TOWN_FILE_LINE, line);

        assertThatThrownBy(() -> loader.check(archive, manifest("town_files", 2)))
                .isInstanceOf(InvalidArchiveException.class)
                .hasMessageStartingWith(message);
    }

    @Test
    void stage_sameIdTwice_isRefusedWithLineOfSecond() throws IOException {
        writeFile("town_files.jsonl", TOWN_FILE_LINE, TOWN_FILE_LINE);

        assertThatThrownBy(() -> loader.stage(archive, manifest("town_files", 2)))
                .isInstanceOf(InvalidArchiveException.class)
                .hasMessageStartingWith("town_files.jsonl line 2: ");
    }

    @Test
    void stage_documentsBreakingUniqueIndex_isRefusedBeforeReplacing() throws IOException {
        writeFile(
                "companies.jsonl",
                "{\"_id\": \"company-1\", \"nameKey\": \"example\"}",
                "{\"_id\": \"company-2\", \"nameKey\": \"example\"}");

        assertThatThrownBy(() -> loader.stage(archive, manifest("companies", 2)))
                .isInstanceOf(InvalidArchiveException.class)
                .hasMessageStartingWith("The archive breaks an index of the store: ");
    }

    @Test
    void stage_moreDocumentsThanBatch_stagesAllOfThem() throws IOException {
        int towns = MongoArchiveLoader.BATCH * 2 + 1;
        writeFile(
                "towns.jsonl",
                IntStream.rangeClosed(1, towns)
                        .mapToObj(id -> "{\"_id\": " + id + ", \"country\": \"CH\"}")
                        .toArray(String[]::new));

        loader.stage(archive, manifest("towns", towns));

        assertThat(mongo.getCollection(MongoArchiveLoader.STAGED_PREFIX + TownDocument.COLLECTION)
                        .countDocuments())
                .isEqualTo(2001L);
    }

    @Test
    void replace_staged_putsDocumentsInPlaceAsWritten() throws IOException {
        writeFile("company_logos.jsonl", LOGO_LINE);
        loader.stage(archive, manifest("company_logos", 1));

        loader.replace();

        assertThat(mongo.findById("company-1", Document.class, MongoCompanyLogoStore.COLLECTION))
                .isEqualTo(Document.parse(LOGO_LINE));
    }

    @Test
    void replace_collectionArchiveLeavesOut_endsUpEmpty() throws IOException {
        mongo.getCollection(TownFileDocument.COLLECTION).insertOne(Document.parse(TOWN_FILE_LINE));
        writeFile("company_logos.jsonl", LOGO_LINE);
        loader.stage(archive, manifest("company_logos", 1));

        loader.replace();

        assertThat(mongo.getCollection(TownFileDocument.COLLECTION).countDocuments())
                .isZero();
    }

    @Test
    void replace_archiveOfCurrentSchema_keepsIndexesOfStore() throws IOException {
        loader.stage(archive, manifest("companies", 0));

        loader.replace();

        assertThat(documents.indexNames(CompanyDocument.COLLECTION)).contains(MongoIndexes.COMPANY_NAME_KEY_INDEX);
        assertThat(documents.indexNames(RunDocument.COLLECTION))
                .contains(OpenRunIndex.NAME, MongoIndexes.RUN_SOURCE_INDEX);
        assertThat(documents.indexNames(MongoRequestBudget.COLLECTION)).contains(MongoIndexes.BUDGET_EXPIRY_INDEX);
    }

    @Test
    void replace_staged_leavesNothingStaged() throws IOException {
        loader.stage(archive, manifest("companies", 0));

        loader.replace();

        assertThat(mongo.getCollectionNames()).noneMatch(name -> name.startsWith(MongoArchiveLoader.STAGED_PREFIX));
    }

    @Test
    void createIndexes_afterReplaceOfOlderSchema_createsIndexesOfStore() throws IOException {
        loader.stage(archive, new ArchiveManifest(ArchiveScope.FULL, 4, null, new LinkedHashMap<>()));
        loader.replace();

        loader.createIndexes();

        assertThat(documents.indexNames(CompanyDocument.COLLECTION)).contains(MongoIndexes.COMPANY_NAME_KEY_INDEX);
        assertThat(documents.indexNames(RunDocument.COLLECTION)).contains(OpenRunIndex.NAME);
    }

    @Test
    void storedCounts_config_countsCollectionsOfConfig() {
        mongo.getCollection(SourceConfigDocument.COLLECTION)
                .insertMany(List.of(new Document("_id", "jobsch"), new Document("_id", "linkedin")));

        assertThat(loader.storedCounts(ArchiveScope.CONFIG))
                .containsExactly(
                        entry("settings", 0L), entry("sources", 2L), entry("criteria", 0L), entry("companies", 0L));
    }

    @Test
    void storedCounts_full_countsEveryCollectionOfExport() {
        assertThat(loader.storedCounts(ArchiveScope.FULL)).containsOnlyKeys(JsonlFullArchiveWriter.COLLECTIONS);
    }

    @Test
    void switches_sources_namesOnesThatAreOn() throws IOException {
        writeFile(
                "sources.jsonl",
                "{\"_id\": \"jobsch\", \"enabled\": true}",
                "{\"_id\": \"linkedin\", \"enabled\": false}",
                "{\"_id\": \"tecnoempleo\", \"queries\": []}");

        ArchivedSwitches switches = loader.switches(archive, manifest("sources", 3));

        assertThat(switches.enabledSources()).containsExactly("jobsch");
    }

    @ParameterizedTest
    @CsvSource(delimiter = '|', textBlock = """
            {"_id": "settings", "schedule": {"enabled": true}}  | true
            {"_id": "settings", "schedule": {"enabled": false}} | false
            {"_id": "settings"}                                 | false
            """)
    void switches_settings_answersTheirSchedule(String settings, boolean enabled) throws IOException {
        writeFile("settings.jsonl", settings);

        ArchivedSwitches switches = loader.switches(archive, manifest("settings", 1));

        assertThat(switches.scheduleEnabled()).isEqualTo(enabled);
    }

    @Test
    void switches_archiveWithoutSourcesAndSettings_hasNothingOn() {
        ArchivedSwitches switches = loader.switches(archive, manifest("sources", 0));

        assertThat(switches).isEqualTo(new ArchivedSwitches(List.of(), false));
    }

    private static ArchiveManifest manifest(String collection, long count) {
        LinkedHashMap<String, Long> counts = new LinkedHashMap<>();
        counts.put(collection, count);
        return new ArchiveManifest(ArchiveScope.FULL, SchemaSteps.LATEST, null, counts);
    }

    private void writeManifest(String json) throws IOException {
        Files.writeString(archive.resolve("manifest.json"), json);
    }

    private void writeFile(String name, String... lines) throws IOException {
        Files.writeString(archive.resolve(name), String.join("\n", lines) + "\n");
    }
}
