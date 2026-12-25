package io.github.akolpako.jobscrawler.adapter.out.mongo.repository;

import com.mongodb.client.model.UpdateOptions;
import io.github.akolpako.jobscrawler.application.port.out.model.AgentActivity;
import java.time.Duration;
import java.time.Instant;
import java.util.Date;
import java.util.Optional;
import org.bson.Document;
import org.jspecify.annotations.Nullable;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.data.mongodb.core.MongoOperations;
import org.springframework.stereotype.Repository;

/**
 * One document in {@code agent_activity}: {@code {_id: "mcp", at}}. A use is one upsert that matches the document
 * only when its time is more than a minute old; otherwise the insert of the upsert meets the {@code _id} there is,
 * which means that there is nothing to write.
 */
@Repository
public class MongoAgentActivity implements AgentActivity {

    public static final String COLLECTION = "agent_activity";

    private static final String ID = "mcp";
    private static final Duration WRITE_EVERY = Duration.ofMinutes(1);

    private final MongoOperations mongo;

    public MongoAgentActivity(MongoOperations mongo) {
        this.mongo = mongo;
    }

    @Override
    public void used(Instant at) {
        Document outdated = new Document("_id", ID).append("at", new Document("$lt", Date.from(at.minus(WRITE_EVERY))));
        try {
            mongo.execute(
                    COLLECTION,
                    collection -> collection.updateOne(
                            outdated,
                            new Document("$set", new Document("at", Date.from(at))),
                            new UpdateOptions().upsert(true)));
        } catch (DuplicateKeyException ignored) {
            // The kept time is recent enough, or another instance has just written it.
        }
    }

    @Override
    public Optional<Instant> lastUse() {
        @Nullable Document stored = mongo.findById(ID, Document.class, COLLECTION);
        Date at = stored == null ? null : stored.getDate("at");
        return Optional.ofNullable(at).map(Date::toInstant);
    }
}
