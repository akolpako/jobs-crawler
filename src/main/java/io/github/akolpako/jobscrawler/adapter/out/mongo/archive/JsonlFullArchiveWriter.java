package io.github.akolpako.jobscrawler.adapter.out.mongo.archive;

import com.mongodb.client.MongoCursor;
import com.mongodb.client.model.Sorts;
import io.github.akolpako.jobscrawler.adapter.out.mongo.ApplicationDocument;
import io.github.akolpako.jobscrawler.adapter.out.mongo.CompanyDocument;
import io.github.akolpako.jobscrawler.adapter.out.mongo.CriteriaDocument;
import io.github.akolpako.jobscrawler.adapter.out.mongo.CvDocument;
import io.github.akolpako.jobscrawler.adapter.out.mongo.CvFitDocument;
import io.github.akolpako.jobscrawler.adapter.out.mongo.DuplicateDecisionDocument;
import io.github.akolpako.jobscrawler.adapter.out.mongo.ModelAnswerDocument;
import io.github.akolpako.jobscrawler.adapter.out.mongo.ModelCallDocument;
import io.github.akolpako.jobscrawler.adapter.out.mongo.ModelKeyDocument;
import io.github.akolpako.jobscrawler.adapter.out.mongo.ModelSettingsDocument;
import io.github.akolpako.jobscrawler.adapter.out.mongo.PlaceAliasDocument;
import io.github.akolpako.jobscrawler.adapter.out.mongo.PlaceDocument;
import io.github.akolpako.jobscrawler.adapter.out.mongo.RuleProposalDocument;
import io.github.akolpako.jobscrawler.adapter.out.mongo.RunDocument;
import io.github.akolpako.jobscrawler.adapter.out.mongo.SettingsDocument;
import io.github.akolpako.jobscrawler.adapter.out.mongo.SourceConfigDocument;
import io.github.akolpako.jobscrawler.adapter.out.mongo.TownDocument;
import io.github.akolpako.jobscrawler.adapter.out.mongo.TownFileDocument;
import io.github.akolpako.jobscrawler.adapter.out.mongo.VacancyDocument;
import io.github.akolpako.jobscrawler.adapter.out.mongo.lock.ShedLocks;
import io.github.akolpako.jobscrawler.adapter.out.mongo.repository.MongoAgentActivity;
import io.github.akolpako.jobscrawler.adapter.out.mongo.repository.MongoCompanyLogoStore;
import io.github.akolpako.jobscrawler.adapter.out.mongo.repository.MongoCvFileStore;
import io.github.akolpako.jobscrawler.adapter.out.mongo.repository.MongoLimitResets;
import io.github.akolpako.jobscrawler.adapter.out.mongo.repository.MongoRefusalResets;
import io.github.akolpako.jobscrawler.adapter.out.mongo.repository.MongoRequestBudget;
import io.github.akolpako.jobscrawler.adapter.out.mongo.schema.MongoSchemaStore;
import io.github.akolpako.jobscrawler.application.port.in.config.ArchiveSink;
import io.github.akolpako.jobscrawler.application.port.out.config.DatabaseArchiveWriter;
import java.time.Instant;
import java.util.List;
import java.util.Set;
import java.util.Spliterator;
import java.util.Spliterators;
import java.util.stream.Stream;
import java.util.stream.StreamSupport;
import org.bson.Document;
import org.bson.json.JsonMode;
import org.bson.json.JsonWriterSettings;
import org.springframework.data.mongodb.core.MongoOperations;
import org.springframework.stereotype.Component;

/**
 * Writes the raw documents of every collection of data, past the mapping, so that documents of older shapes and
 * fields the server does not read go along. One document per line in canonical Extended JSON, which keeps the BSON
 * types (a version is a 64-bit number, a logo binary); only {@code _class} is left out. The locks belong to the
 * running instances and the schema number is the manifest's {@code schemaVersion}, so neither goes to the archive.
 * The AI settings and the keys of the providers belong to this machine: an archive neither carries nor replaces them.
 * Nor does it carry the CV: it holds the name and contacts of the user, and the archive is downloaded and passed on.
 * The journal of model calls stays out too: it is short-lived diagnostics that TTL indexes end, and its answers quote
 * vacancies. When an agent last called is a fact of this installation, not of its data, and stays out as well.
 */
@Component
public class JsonlFullArchiveWriter implements DatabaseArchiveWriter {

    static final String FULL_SCOPE = "full";

    /** Documents that point to others come before them: what a later file lacks was deleted in the meantime. */
    static final List<String> COLLECTIONS = List.of(
            VacancyDocument.COLLECTION,
            ApplicationDocument.COLLECTION,
            DuplicateDecisionDocument.COLLECTION,
            RunDocument.COLLECTION,
            RuleProposalDocument.COLLECTION,
            CriteriaDocument.COLLECTION,
            SettingsDocument.COLLECTION,
            SourceConfigDocument.COLLECTION,
            CompanyDocument.COLLECTION,
            MongoCompanyLogoStore.COLLECTION,
            PlaceAliasDocument.COLLECTION,
            PlaceDocument.COLLECTION,
            TownFileDocument.COLLECTION,
            TownDocument.COLLECTION,
            MongoRequestBudget.COLLECTION,
            MongoLimitResets.COLLECTION,
            MongoRefusalResets.COLLECTION);

    static final Set<String> LEFT_OUT = Set.of(
            ShedLocks.COLLECTION,
            MongoSchemaStore.COLLECTION,
            ModelSettingsDocument.COLLECTION,
            ModelKeyDocument.COLLECTION,
            CvDocument.COLLECTION,
            MongoCvFileStore.COLLECTION,
            CvFitDocument.COLLECTION,
            ModelCallDocument.COLLECTION,
            ModelAnswerDocument.COLLECTION,
            MongoAgentActivity.COLLECTION);

    private static final JsonWriterSettings LINE =
            JsonWriterSettings.builder().outputMode(JsonMode.EXTENDED).build();
    private static final JsonWriterSettings INDENTED = JsonWriterSettings.builder()
            .outputMode(JsonMode.RELAXED)
            .indent(true)
            .build();
    private static final String EXTENSION = ".jsonl";
    private static final String CLASS = "_class";

    private final MongoOperations mongo;

    JsonlFullArchiveWriter(MongoOperations mongo) {
        this.mongo = mongo;
    }

    @Override
    public void write(int schemaVersion, Instant exportedAt, ArchiveSink sink) {
        Document counts = new Document();
        COLLECTIONS.forEach(collection -> counts.put(collection, sink.file(collection + EXTENSION, lines(collection))));
        Document manifest = new Document("schemaVersion", schemaVersion)
                .append("scope", FULL_SCOPE)
                .append("exportedAt", exportedAt.toString())
                .append("counts", counts);
        sink.file(JsonlConfigArchiveReader.MANIFEST, Stream.of(manifest.toJson(INDENTED)));
    }

    private Stream<String> lines(String collection) {
        MongoCursor<Document> cursor = mongo.getCollection(collection)
                .find()
                .sort(Sorts.ascending("_id"))
                .iterator();
        return StreamSupport.stream(Spliterators.spliteratorUnknownSize(cursor, Spliterator.ORDERED), false)
                .onClose(cursor::close)
                .map(JsonlFullArchiveWriter::line);
    }

    private static String line(Document document) {
        document.remove(CLASS);
        return document.toJson(LINE);
    }
}
