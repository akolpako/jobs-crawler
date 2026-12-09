package io.github.akolpako.jobscrawler.adapter.out.mongo.repository;

import com.mongodb.client.MongoCollection;
import com.mongodb.client.model.Filters;
import io.github.akolpako.jobscrawler.application.port.out.cv.CvFileStore;
import java.time.Instant;
import java.util.Date;
import java.util.Objects;
import java.util.Optional;
import org.bson.Document;
import org.bson.conversions.Bson;
import org.bson.types.Binary;
import org.jspecify.annotations.Nullable;
import org.springframework.data.mongodb.core.MongoOperations;
import org.springframework.stereotype.Repository;

/**
 * {@code cv_files}: {@code {_id: <cvId>, bytes: <binary>, at: <date>}}. A file is inserted once under its own
 * {@code cvId} and deleted, never replaced, so it carries no version. Neither export carries it.
 */
@Repository
public class MongoCvFileStore implements CvFileStore {

    public static final String COLLECTION = "cv_files";
    private static final String ID = "_id";
    private static final String BYTES = "bytes";
    private static final String AT = "at";

    private final MongoOperations mongo;

    MongoCvFileStore(MongoOperations mongo) {
        this.mongo = mongo;
    }

    @Override
    public void insert(String cvId, byte[] bytes, Instant at) {
        collection()
                .insertOne(
                        new Document(ID, cvId).append(BYTES, new Binary(bytes)).append(AT, Date.from(at)));
    }

    @Override
    public Optional<byte[]> find(String cvId) {
        return Optional.ofNullable(collection().find(Filters.eq(ID, cvId)).first())
                .map(document -> Objects.requireNonNull(document.get(BYTES, Binary.class), "cv_files.bytes")
                        .getData());
    }

    @Override
    public void delete(String cvId) {
        collection().deleteOne(Filters.eq(ID, cvId));
    }

    @Override
    public long deleteOrphans(@Nullable String keep, Instant before) {
        Bson old = Filters.lt(AT, Date.from(before));
        Bson orphans = keep == null ? old : Filters.and(old, Filters.ne(ID, keep));
        return collection().deleteMany(orphans).getDeletedCount();
    }

    /** The driver's own collection: the template would turn an id written like an object id into one. */
    private MongoCollection<Document> collection() {
        return mongo.getCollection(COLLECTION);
    }
}
