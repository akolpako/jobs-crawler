package io.github.akolpako.jobscrawler.adapter.out.mongo.repository;

import com.mongodb.client.model.UpdateOptions;
import io.github.akolpako.jobscrawler.application.port.out.evaluation.RefusalResets;
import java.time.Instant;
import java.util.Date;
import java.util.Optional;
import org.bson.Document;
import org.jspecify.annotations.Nullable;
import org.springframework.data.mongodb.core.MongoOperations;
import org.springframework.stereotype.Repository;

/**
 * One document in {@code refusal_resets}: {@code {_id: "built_in", at, version}}. A reset is one atomic upsert with
 * {@code $max} on the time and {@code $inc} on the version, so an instance whose clock is behind never moves the time
 * back and a whole write of the document is never needed.
 */
@Repository
public class MongoRefusalResets implements RefusalResets {

    public static final String COLLECTION = "refusal_resets";

    static final String ID = "built_in";

    private final MongoOperations mongo;

    public MongoRefusalResets(MongoOperations mongo) {
        this.mongo = mongo;
    }

    @Override
    public void record(Instant at) {
        mongo.execute(
                COLLECTION,
                collection -> collection.updateOne(
                        new Document("_id", ID),
                        new Document("$max", new Document("at", Date.from(at)))
                                .append("$inc", new Document("version", 1L)),
                        new UpdateOptions().upsert(true)));
    }

    @Override
    public Optional<Instant> last() {
        @Nullable Document stored = mongo.findById(ID, Document.class, COLLECTION);
        Date at = stored == null ? null : stored.getDate("at");
        return Optional.ofNullable(at).map(Date::toInstant);
    }
}
