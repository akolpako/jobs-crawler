package io.github.akolpako.jobscrawler.adapter.out.mongo;

import java.util.List;
import org.assertj.core.api.Assertions;
import org.bson.Document;
import org.bson.types.ObjectId;
import org.springframework.data.mongodb.core.MongoOperations;
import org.springframework.data.mongodb.core.index.IndexInfo;

/** Documents as Mongo stores them, read past the adapter's mapping. Import it into the test context. */
public final class StoredDocuments {

    private final MongoOperations mongo;

    StoredDocuments(MongoOperations mongo) {
        this.mongo = mongo;
    }

    /** A string id that is a valid {@link ObjectId} is read as one. */
    Document of(String collection, Object id) {
        Object key = id instanceof String hex && ObjectId.isValid(hex) ? new ObjectId(hex) : id;
        Document document = mongo.findById(key, Document.class, collection);
        Assertions.assertThat(document).as("document %s in %s", id, collection).isNotNull();
        return document;
    }

    public StoredDocumentAssert assertThat(String collection, Object id) {
        return StoredDocumentAssert.assertThat(of(collection, id)).as(collection);
    }

    /** The one document of a collection whose ids the adapter makes up. */
    public StoredDocumentAssert assertThatOnly(String collection) {
        List<Document> stored = mongo.findAll(Document.class, collection);
        Assertions.assertThat(stored).as("documents in %s", collection).hasSize(1);
        return StoredDocumentAssert.assertThat(stored.getFirst()).as(collection);
    }

    public List<String> indexNames(String collection) {
        return mongo.indexOps(collection).getIndexInfo().stream()
                .map(IndexInfo::getName)
                .toList();
    }
}
