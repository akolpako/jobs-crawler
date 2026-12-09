package io.github.akolpako.jobscrawler.adapter.out.mongo.repository;

import com.mongodb.client.model.UpdateOptions;
import io.github.akolpako.jobscrawler.application.port.out.collect.LimitResets;
import java.time.Instant;
import java.util.Date;
import java.util.Optional;
import org.bson.Document;
import org.jspecify.annotations.Nullable;
import org.springframework.data.mongodb.core.MongoOperations;
import org.springframework.stereotype.Repository;

/**
 * One document per source in {@code limit_resets}: {@code {_id: "linkedin", at}}. A reset is one atomic upsert with
 * {@code $max}, so it needs no version, and an instance whose clock is behind never moves the time back.
 */
@Repository
public class MongoLimitResets implements LimitResets {

    public static final String COLLECTION = "limit_resets";

    private final MongoOperations mongo;

    public MongoLimitResets(MongoOperations mongo) {
        this.mongo = mongo;
    }

    @Override
    public void record(String source, Instant at) {
        mongo.execute(
                COLLECTION,
                collection -> collection.updateOne(
                        new Document("_id", source),
                        new Document("$max", new Document("at", Date.from(at))),
                        new UpdateOptions().upsert(true)));
    }

    @Override
    public Optional<Instant> last(String source) {
        @Nullable Document stored = mongo.findById(source, Document.class, COLLECTION);
        Date at = stored == null ? null : stored.getDate("at");
        return Optional.ofNullable(at).map(Date::toInstant);
    }
}
