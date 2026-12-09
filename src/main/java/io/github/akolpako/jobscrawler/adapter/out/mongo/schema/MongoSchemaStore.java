package io.github.akolpako.jobscrawler.adapter.out.mongo.schema;

import static org.springframework.data.mongodb.core.query.Criteria.where;
import static org.springframework.data.mongodb.core.query.Query.query;

import io.github.akolpako.jobscrawler.adapter.out.mongo.lock.ShedLocks;
import io.github.akolpako.jobscrawler.application.port.out.config.SchemaStore;
import java.util.Optional;
import org.bson.Document;
import org.springframework.data.mongodb.core.MongoOperations;
import org.springframework.data.mongodb.core.query.Update;
import org.springframework.stereotype.Component;

/**
 * The schema version as the document {@code {_id: "schema", schemaVersion: 4}} of the collection
 * {@value #COLLECTION}, the lock as the document {@value #LOCK} of {@link ShedLocks}.
 */
@Component
public class MongoSchemaStore implements SchemaStore {

    public static final String COLLECTION = "schema";
    static final String LOCK = "schema";
    static final String ID = "schema";
    static final String FIELD = "schemaVersion";

    private final MongoOperations mongo;
    private final ShedLocks locks;

    public MongoSchemaStore(MongoOperations mongo, ShedLocks locks) {
        this.mongo = mongo;
        this.locks = locks;
    }

    @Override
    public int version() {
        Document stored = mongo.findById(ID, Document.class, COLLECTION);
        if (stored == null) {
            return 0;
        }
        if (!(stored.get(FIELD) instanceof Integer version) || version < 0) {
            throw new IllegalStateException("The schema document has no schema version: " + stored.toJson());
        }
        return version;
    }

    @Override
    public void record(int version) {
        mongo.upsert(query(where("_id").is(ID)), new Update().max(FIELD, version), COLLECTION);
    }

    @Override
    public void reset(int version) {
        mongo.upsert(query(where("_id").is(ID)), new Update().set(FIELD, version), COLLECTION);
    }

    @Override
    public Optional<Held> tryLock() {
        return locks.tryAcquire(LOCK).map(lock -> lock::release);
    }
}
