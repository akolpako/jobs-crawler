package io.github.akolpako.jobscrawler.adapter.out.mongo.repository;

import com.mongodb.client.model.FindOneAndUpdateOptions;
import com.mongodb.client.model.ReturnDocument;
import io.github.akolpako.jobscrawler.application.port.out.collect.RequestBudget;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.Date;
import java.util.List;
import org.bson.Document;
import org.jspecify.annotations.Nullable;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.data.mongodb.core.MongoOperations;
import org.springframework.stereotype.Repository;

/**
 * One document per source and day in {@code request_budget}:
 * {@code {_id: "jobsch:2026-11-14", source, day, reserved, expireAt}}. A reservation is one atomic
 * {@code findAndModify} with an update pipeline, so parallel reservations never go over the limit together; a return
 * is one {@code updateOne} with a pipeline, without upsert. A TTL
 * index on {@code expireAt} removes a document three days after its day began in UTC, which is after the day
 * ends in any zone.
 */
@Repository
public class MongoRequestBudget implements RequestBudget {

    public static final String COLLECTION = "request_budget";

    private final MongoOperations mongo;

    public MongoRequestBudget(MongoOperations mongo) {
        this.mongo = mongo;
    }

    @Override
    public int reserve(String source, LocalDate day, int wanted, int limit) {
        if (wanted < 1 || limit < 1) {
            throw new IllegalArgumentException("wanted and limit must be positive");
        }
        int before;
        try {
            before = reserveAndGetPrevious(source, day, wanted, limit);
        } catch (DuplicateKeyException e) {
            // Two first reservations of the day upserted at once; the document exists now.
            before = reserveAndGetPrevious(source, day, wanted, limit);
        }
        return reservedAfter(before, wanted, limit) - before;
    }

    @Override
    public void giveBack(String source, LocalDate day, int unused) {
        if (unused < 1) {
            throw new IllegalArgumentException("unused must be positive");
        }
        Document lowered = new Document("$max", List.of(0, new Document("$subtract", List.of("$reserved", unused))));
        mongo.execute(
                COLLECTION,
                collection -> collection.updateOne(
                        new Document("_id", source + ":" + day),
                        List.of(new Document("$set", new Document("reserved", lowered)))));
    }

    @Override
    public int reserved(String source, LocalDate day) {
        @Nullable Document stored = mongo.findById(source + ":" + day, Document.class, COLLECTION);
        Number count = stored == null ? null : stored.get("reserved", Number.class);
        return count == null ? 0 : count.intValue();
    }

    @Override
    public void clear(String source, LocalDate day) {
        mongo.execute(
                COLLECTION,
                collection -> collection.updateOne(
                        new Document("_id", source + ":" + day), new Document("$set", new Document("reserved", 0))));
    }

    /** The update the pipeline makes, for the count it returns. */
    private static int reservedAfter(int reserved, int wanted, int limit) {
        return Math.max(reserved, Math.min(limit, reserved + wanted));
    }

    private int reserveAndGetPrevious(String source, LocalDate day, int wanted, int limit) {
        Document reserved = new Document("$ifNull", List.of("$reserved", 0));
        Document set = new Document(
                "$set",
                new Document()
                        .append("source", new Document("$literal", source))
                        .append("day", new Document("$literal", day.toString()))
                        .append(
                                "expireAt",
                                Date.from(day.plusDays(3)
                                        .atStartOfDay(ZoneOffset.UTC)
                                        .toInstant()))
                        .append(
                                "reserved",
                                new Document(
                                        "$max",
                                        List.of(
                                                reserved,
                                                new Document(
                                                        "$min",
                                                        List.of(
                                                                limit,
                                                                new Document("$add", List.of(reserved, wanted))))))));
        @Nullable
        Document previous = mongo.execute(
                COLLECTION,
                collection -> collection.findOneAndUpdate(
                        new Document("_id", source + ":" + day),
                        List.of(set),
                        new FindOneAndUpdateOptions().upsert(true).returnDocument(ReturnDocument.BEFORE)));
        if (previous == null) {
            return 0;
        }
        Number count = previous.get("reserved", Number.class);
        return count == null ? 0 : count.intValue();
    }
}
