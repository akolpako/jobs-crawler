package io.github.akolpako.jobscrawler.adapter.out.mongo.archive;

import static org.assertj.core.api.Assertions.assertThat;

import com.tngtech.archunit.core.domain.JavaClass;
import com.tngtech.archunit.core.importer.ClassFileImporter;
import com.tngtech.archunit.core.importer.ImportOption;
import io.github.akolpako.jobscrawler.adapter.out.mongo.MongoSliceTest;
import io.github.akolpako.jobscrawler.adapter.out.mongo.StoredDocumentAssert;
import io.github.akolpako.jobscrawler.adapter.out.mongo.TownFileDocument;
import io.github.akolpako.jobscrawler.adapter.out.mongo.VacancyDocument;
import io.github.akolpako.jobscrawler.adapter.out.mongo.lock.ShedLocks;
import io.github.akolpako.jobscrawler.adapter.out.mongo.repository.MongoCompanyLogoStore;
import io.github.akolpako.jobscrawler.adapter.out.mongo.repository.MongoSettingsRepository;
import io.github.akolpako.jobscrawler.adapter.out.mongo.schema.MongoSchemaStore;
import io.github.akolpako.jobscrawler.application.port.in.config.ArchiveSink;
import io.github.akolpako.jobscrawler.domain.fixture.SettingsFixture;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Date;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import org.bson.Document;
import org.bson.types.Binary;
import org.bson.types.ObjectId;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.mongodb.core.MongoOperations;

@MongoSliceTest
class JsonlFullArchiveWriterTest {

    private static final Instant EXPORTED_AT = Instant.parse("2026-11-27T10:00:00Z");
    private static final int DATABASE_SCHEMA = 8;
    private static final String MANIFEST = "manifest.json";

    @Autowired
    private JsonlFullArchiveWriter writer;

    @Autowired
    private MongoSettingsRepository settings;

    @Autowired
    private MongoOperations mongo;

    private final CollectedFiles files = new CollectedFiles();

    @ParameterizedTest
    @ValueSource(
            strings = {
                "vacancies",
                "applications",
                "duplicate_decisions",
                "runs",
                "rule_proposals",
                "criteria",
                "settings",
                "sources",
                "companies",
                "company_logos",
                "place_aliases",
                "places",
                "town_files",
                "towns",
                "request_budget"
            })
    void write_documentOfCollection_writesItToFileOfCollection(String collection) {
        mongo.getCollection(collection).insertOne(new Document("_id", "doc-1").append("note", "kept"));

        writer.write(DATABASE_SCHEMA, EXPORTED_AT, files);

        assertThat(files.lines(collection + ".jsonl")).containsExactly("{\"_id\": \"doc-1\", \"note\": \"kept\"}");
    }

    @Test
    void write_documentWithBsonTypes_writesLineThatParsesToSameDocument() {
        Document logo = new Document("_id", new ObjectId("6a1f00000000000000000001"))
                .append("png", new Binary(new byte[] {(byte) 0x89, 'P', 'N', 'G'}))
                .append("at", Date.from(EXPORTED_AT))
                .append("version", 3L)
                .append("similarity", 1.0)
                .append("count", 2);
        mongo.getCollection(MongoCompanyLogoStore.COLLECTION).insertOne(logo);

        writer.write(DATABASE_SCHEMA, EXPORTED_AT, files);

        assertThat(Document.parse(files.lines("company_logos.jsonl").getFirst()))
                .isEqualTo(logo);
    }

    @Test
    void write_documentSavedByRepository_leavesOutClassAndKeepsVersion() {
        settings.save(SettingsFixture.create().build());

        writer.write(DATABASE_SCHEMA, EXPORTED_AT, files);

        StoredDocumentAssert.assertThat(
                        Document.parse(files.lines("settings.jsonl").getFirst()))
                .hasNoFields("_class")
                .hasField("version", 0L);
    }

    @Test
    void write_severalDocuments_writesThemById() {
        mongo.getCollection(MongoCompanyLogoStore.COLLECTION)
                .insertMany(List.of(new Document("_id", "company-2"), new Document("_id", "company-1")));

        writer.write(DATABASE_SCHEMA, EXPORTED_AT, files);

        assertThat(files.lines("company_logos.jsonl"))
                .containsExactly("{\"_id\": \"company-1\"}", "{\"_id\": \"company-2\"}");
    }

    @Test
    void write_locksAndSchema_leavesThemOut() {
        mongo.getCollection(ShedLocks.COLLECTION).insertOne(new Document("_id", "collect"));
        mongo.getCollection(MongoSchemaStore.COLLECTION)
                .insertOne(new Document("_id", "schema").append("schemaVersion", 8));

        writer.write(DATABASE_SCHEMA, EXPORTED_AT, files);

        assertThat(files.names()).containsExactly(MANIFEST);
    }

    @Test
    void write_storedDocuments_countsThemInManifestWrittenLast() {
        mongo.getCollection(MongoCompanyLogoStore.COLLECTION)
                .insertMany(List.of(new Document("_id", "company-1"), new Document("_id", "company-2")));
        mongo.getCollection(TownFileDocument.COLLECTION).insertOne(new Document("_id", "CH"));

        writer.write(DATABASE_SCHEMA, EXPORTED_AT, files);

        assertThat(files.names()).containsExactly("company_logos.jsonl", "town_files.jsonl", MANIFEST);
        StoredDocumentAssert.assertThat(files.manifest()).hasField("counts", Document.parse("""
                        {"vacancies": 0, "applications": 0, "duplicate_decisions": 0, "runs": 0,
                         "rule_proposals": 0, "criteria": 0, "settings": 0, "sources": 0, "companies": 0,
                         "company_logos": 2, "place_aliases": 0, "places": 0, "town_files": 1, "towns": 0,
                         "request_budget": 0, "limit_resets": 0, "refusal_resets": 0}"""));
    }

    @Test
    void write_emptyDatabase_writesManifestOfFullScope() {
        writer.write(DATABASE_SCHEMA, EXPORTED_AT, files);

        StoredDocumentAssert.assertThat(files.manifest())
                .hasField("schemaVersion", 8)
                .hasField("scope", "full")
                .hasField("exportedAt", "2026-11-27T10:00:00Z");
    }

    @ParameterizedTest
    @ValueSource(strings = {"cv", "cv_files"})
    void write_documentOfCv_leavesItOut(String collection) {
        mongo.getCollection(collection).insertOne(new Document("_id", "cv").append("fileName", "alex-example-cv.pdf"));

        writer.write(DATABASE_SCHEMA, EXPORTED_AT, files);

        assertThat(files.names()).containsExactly(MANIFEST);
    }

    @ParameterizedTest
    @ValueSource(strings = {"model_calls", "model_answers"})
    void write_documentOfModelCallJournal_leavesItOut(String collection) {
        mongo.getCollection(collection).insertOne(new Document("_id", "call-1").append("runId", "run-1"));

        writer.write(DATABASE_SCHEMA, EXPORTED_AT, files);

        assertThat(files.names()).containsExactly(MANIFEST);
    }

    @Test
    void collections_everyCollectionOfStore_isWrittenOrLeftOut() {
        Set<String> declared = declaredCollections();

        assertThat(Stream.concat(JsonlFullArchiveWriter.COLLECTIONS.stream(), JsonlFullArchiveWriter.LEFT_OUT.stream()))
                .containsExactlyInAnyOrderElementsOf(declared);
    }

    private static Set<String> declaredCollections() {
        return new ClassFileImporter()
                        .withImportOption(ImportOption.Predefined.DO_NOT_INCLUDE_TESTS)
                        .importPackagesOf(VacancyDocument.class)
                        .stream()
                        .filter(javaClass ->
                                javaClass.getPackageName().startsWith(VacancyDocument.class.getPackageName()))
                        .filter(javaClass -> javaClass.tryGetField("COLLECTION").isPresent())
                        .map(JsonlFullArchiveWriterTest::collectionOf)
                        .collect(Collectors.toSet());
    }

    private static String collectionOf(JavaClass javaClass) {
        try {
            return (String) javaClass.reflect().getDeclaredField("COLLECTION").get(null);
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException("Cannot read the collection of " + javaClass.getName(), e);
        }
    }

    private static final class CollectedFiles implements ArchiveSink {

        private final Map<String, List<String>> files = new LinkedHashMap<>();

        @Override
        public long file(String name, Stream<String> lines) {
            try (lines) {
                List<String> written = lines.toList();
                if (!written.isEmpty()) {
                    files.put(name, new ArrayList<>(written));
                }
                return written.size();
            }
        }

        List<String> names() {
            return List.copyOf(files.keySet());
        }

        List<String> lines(String name) {
            return files.getOrDefault(name, List.of());
        }

        Document manifest() {
            return Document.parse(String.join("\n", lines(MANIFEST)));
        }
    }
}
