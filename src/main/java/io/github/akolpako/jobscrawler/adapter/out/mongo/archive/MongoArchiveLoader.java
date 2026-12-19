package io.github.akolpako.jobscrawler.adapter.out.mongo.archive;

import com.mongodb.MongoBulkWriteException;
import com.mongodb.MongoException;
import com.mongodb.MongoNamespace;
import com.mongodb.client.MongoCollection;
import com.mongodb.client.model.RenameCollectionOptions;
import io.github.akolpako.jobscrawler.adapter.out.mongo.CompanyDocument;
import io.github.akolpako.jobscrawler.adapter.out.mongo.CriteriaDocument;
import io.github.akolpako.jobscrawler.adapter.out.mongo.RunDocument;
import io.github.akolpako.jobscrawler.adapter.out.mongo.SettingsDocument;
import io.github.akolpako.jobscrawler.adapter.out.mongo.SourceConfigDocument;
import io.github.akolpako.jobscrawler.adapter.out.mongo.schema.MongoIndexes;
import io.github.akolpako.jobscrawler.adapter.out.mongo.schema.OpenRunIndex;
import io.github.akolpako.jobscrawler.application.config.SchemaSteps;
import io.github.akolpako.jobscrawler.application.port.in.config.ArchiveScope;
import io.github.akolpako.jobscrawler.application.port.out.config.ArchiveManifest;
import io.github.akolpako.jobscrawler.application.port.out.config.ArchiveRefusal;
import io.github.akolpako.jobscrawler.application.port.out.config.ArchivedSwitches;
import io.github.akolpako.jobscrawler.application.port.out.config.DatabaseArchiveLoader;
import io.github.akolpako.jobscrawler.application.port.out.config.InvalidArchiveException;
import io.github.akolpako.jobscrawler.domain.config.Schedule;
import java.io.BufferedReader;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.SequencedMap;
import java.util.Set;
import java.util.TreeSet;
import java.util.function.Consumer;
import java.util.stream.Stream;
import org.bson.Document;
import org.springframework.dao.DataAccessException;
import org.springframework.data.mongodb.core.MongoOperations;
import org.springframework.stereotype.Component;

/**
 * Stages a {@code full} archive in collections named {@value #STAGED_PREFIX}{@code <collection>}, every collection
 * of the export, empty ones included, so that renaming them over the stored ones replaces the whole database. The
 * lines are documents in Extended JSON as the export writes them and go in as they are, in batches.
 */
@Component
public class MongoArchiveLoader implements DatabaseArchiveLoader {

    static final String STAGED_PREFIX = "import_";
    static final int BATCH = 1000;

    private static final String EXTENSION = ".jsonl";
    private static final List<String> CONFIG_COLLECTIONS = List.of(
            SettingsDocument.COLLECTION,
            SourceConfigDocument.COLLECTION,
            CriteriaDocument.COLLECTION,
            CompanyDocument.COLLECTION);

    private final MongoOperations mongo;
    private final MongoIndexes indexes;
    private final OpenRunIndex openRuns;

    MongoArchiveLoader(MongoOperations mongo, MongoIndexes indexes, OpenRunIndex openRuns) {
        this.mongo = mongo;
        this.indexes = indexes;
        this.openRuns = openRuns;
    }

    @Override
    public ArchiveManifest manifest(Path archive) {
        return ManifestFile.read(archive);
    }

    @Override
    public void check(Path archive, ArchiveManifest manifest) {
        checkCollections(archive, manifest);
        JsonlFullArchiveWriter.COLLECTIONS.forEach(collection -> read(archive, collection, manifest, batch -> {}));
    }

    @Override
    public ArchivedSwitches switches(Path archive, ArchiveManifest manifest) {
        List<String> enabled = documents(archive, SourceConfigDocument.COLLECTION, manifest).stream()
                .filter(source -> Boolean.TRUE.equals(source.get("enabled")))
                .map(source -> String.valueOf(source.get("_id")))
                .toList();
        boolean scheduled = documents(archive, SettingsDocument.COLLECTION, manifest).stream()
                .filter(settings -> SettingsDocument.ID.equals(settings.get("_id")))
                .anyMatch(MongoArchiveLoader::scheduleEnabled);
        return new ArchivedSwitches(enabled, scheduled);
    }

    @Override
    public SequencedMap<String, Long> storedCounts(ArchiveScope scope) {
        List<String> collections = switch (scope) {
            case CONFIG -> CONFIG_COLLECTIONS;
            case FULL -> JsonlFullArchiveWriter.COLLECTIONS;
        };
        SequencedMap<String, Long> counts = new LinkedHashMap<>();
        collections.forEach(collection ->
                counts.put(collection, mongo.getCollection(collection).countDocuments()));
        return counts;
    }

    @Override
    public void stage(Path archive, ArchiveManifest manifest) {
        discard();
        checkCollections(archive, manifest);
        for (String collection : JsonlFullArchiveWriter.COLLECTIONS) {
            String staged = staged(collection);
            mongo.createCollection(staged);
            read(archive, collection, manifest, batch -> insert(staged, batch));
        }
        if (manifest.schemaVersion() == SchemaSteps.LATEST) {
            indexStaged();
        }
    }

    @Override
    public void replace() {
        for (String collection : JsonlFullArchiveWriter.COLLECTIONS) {
            MongoCollection<Document> staged = mongo.getCollection(staged(collection));
            staged.renameCollection(
                    new MongoNamespace(staged.getNamespace().getDatabaseName(), collection),
                    new RenameCollectionOptions().dropTarget(true));
        }
    }

    @Override
    public void createIndexes() {
        indexes.create(collection -> collection);
        openRuns.create(RunDocument.COLLECTION);
    }

    @Override
    public void discard() {
        mongo.getCollectionNames().stream()
                .filter(name -> name.startsWith(STAGED_PREFIX))
                .forEach(mongo::dropCollection);
    }

    private static String staged(String collection) {
        return STAGED_PREFIX + collection;
    }

    private static void checkCollections(Path archive, ArchiveManifest manifest) {
        Set<String> unknown = new TreeSet<>(manifest.counts().keySet());
        unknown.addAll(collectionFiles(archive));
        JsonlFullArchiveWriter.COLLECTIONS.forEach(unknown::remove);
        if (!unknown.isEmpty()) {
            throw new InvalidArchiveException(ArchiveRefusal.UNKNOWN_COLLECTIONS.with(
                    unknown.toString(), JsonlFullArchiveWriter.COLLECTIONS.toString()));
        }
    }

    private static Set<String> collectionFiles(Path archive) {
        try (Stream<Path> files = Files.list(archive)) {
            Set<String> collections = new TreeSet<>();
            files.map(path -> path.getFileName().toString())
                    .filter(name -> name.endsWith(EXTENSION))
                    .forEach(name -> collections.add(name.substring(0, name.length() - EXTENSION.length())));
            return collections;
        } catch (IOException e) {
            throw new UncheckedIOException("Cannot list " + archive, e);
        }
    }

    private static boolean scheduleEnabled(Document settings) {
        return settings.get("schedule") instanceof Document schedule
                ? Boolean.TRUE.equals(schedule.get("enabled"))
                : Schedule.DEFAULT.enabled();
    }

    /** All documents of the file of {@code collection}, for the collections of a few documents. */
    private static List<Document> documents(Path archive, String collection, ArchiveManifest manifest) {
        List<Document> documents = new ArrayList<>();
        read(archive, collection, manifest, batch -> documents.addAll(batch.documents));
        return documents;
    }

    /** Hands the documents of the file of {@code collection} on in batches and checks their number. */
    private static void read(Path archive, String collection, ArchiveManifest manifest, Consumer<Batch> consumer) {
        String file = collection + EXTENSION;
        Path path = archive.resolve(file);
        long read = Files.exists(path) ? readLines(path, file, consumer) : 0;
        long expected = manifest.count(collection);
        if (read != expected) {
            throw new InvalidArchiveException(ArchiveRefusal.COUNT_MISMATCH.with(file, read, expected));
        }
    }

    private static long readLines(Path path, String file, Consumer<Batch> consumer) {
        long read = 0;
        Batch batch = new Batch(file);
        try (BufferedReader lines = Files.newBufferedReader(path, StandardCharsets.UTF_8)) {
            int number = 0;
            for (String line = lines.readLine(); line != null; line = lines.readLine()) {
                number++;
                if (line.isBlank()) {
                    continue;
                }
                batch.add(parse(line, file, number), number);
                read++;
                if (batch.full()) {
                    consumer.accept(batch);
                    batch = new Batch(file);
                }
            }
        } catch (IOException e) {
            throw new UncheckedIOException("Cannot read " + path, e);
        }
        if (!batch.documents.isEmpty()) {
            consumer.accept(batch);
        }
        return read;
    }

    private static Document parse(String line, String file, int number) {
        Document document;
        try {
            document = Document.parse(line);
        } catch (RuntimeException e) {
            throw new InvalidArchiveException(
                    ArchiveRefusal.NOT_JSON_LINE.with(file, number, String.valueOf(e.getMessage())), e);
        }
        if (!document.containsKey("_id")) {
            throw new InvalidArchiveException(ArchiveRefusal.NO_ID.with(file, number));
        }
        return document;
    }

    private void insert(String staged, Batch batch) {
        try {
            mongo.getCollection(staged).insertMany(batch.documents);
        } catch (MongoBulkWriteException e) {
            int index = e.getWriteErrors().getFirst().getIndex();
            throw new InvalidArchiveException(
                    ArchiveRefusal.LINE.with(
                            batch.file,
                            batch.lines.get(index),
                            e.getWriteErrors().getFirst().getMessage()),
                    e);
        }
    }

    private void indexStaged() {
        try {
            indexes.create(MongoArchiveLoader::staged);
            openRuns.create(staged(RunDocument.COLLECTION));
        } catch (DataAccessException | MongoException e) {
            throw new InvalidArchiveException(ArchiveRefusal.INDEX.with(String.valueOf(e.getMessage())), e);
        }
    }

    /** The documents of one insert and the lines they come from, for the message of a refused one. */
    private static final class Batch {

        private final String file;
        private final List<Document> documents = new ArrayList<>(BATCH);
        private final List<Integer> lines = new ArrayList<>(BATCH);

        private Batch(String file) {
            this.file = file;
        }

        private void add(Document document, int line) {
            documents.add(document);
            lines.add(line);
        }

        private boolean full() {
            return documents.size() == BATCH;
        }
    }
}
