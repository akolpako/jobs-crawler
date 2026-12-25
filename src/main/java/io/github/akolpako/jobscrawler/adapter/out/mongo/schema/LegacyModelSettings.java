package io.github.akolpako.jobscrawler.adapter.out.mongo.schema;

import static org.springframework.data.mongodb.core.query.Criteria.where;
import static org.springframework.data.mongodb.core.query.Query.query;

import io.github.akolpako.jobscrawler.adapter.out.mongo.ModelKeyDocument;
import io.github.akolpako.jobscrawler.adapter.out.mongo.ModelSettingsDocument;
import io.github.akolpako.jobscrawler.adapter.out.mongo.repository.Versioned;
import java.math.BigDecimal;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.stream.Stream;
import org.bson.Document;
import org.bson.types.Decimal128;
import org.jspecify.annotations.Nullable;
import org.springframework.data.mongodb.core.MongoOperations;
import org.springframework.data.mongodb.core.query.Query;
import org.springframework.data.mongodb.core.query.Update;

/**
 * The change of the AI settings from a tier or a pair of models to a choice per task. The keys and models are written
 * out here, not taken from the domain: the step must give the same result when those change.
 */
final class LegacyModelSettings {

    private static final String TASKS = "tasks";
    private static final String SHAPE = "shape";
    private static final int TASK_SHAPE = 2;
    private static final List<String> SMALL_TASKS =
            List.of("card_check", "hard_rules", "rejection_check", "translation");
    private static final List<String> LARGE_TASKS = List.of("rating", "company_briefs", "cv_review", "cv_fit");

    /** The level a model works at when a request names none. */
    private static final Map<String, String> DEFAULT_EFFORTS = Map.of(
            "claude-haiku-5-5", "medium",
            "claude-sonnet-5-6", "medium",
            "claude-opus-5-6", "medium",
            "claude-opus-5-5", "medium",
            "claude-sonnet-5-5", "high",
            "claude-sonnet-5", "high",
            "claude-opus-5", "high");

    private final MongoOperations mongo;

    LegacyModelSettings(MongoOperations mongo) {
        this.mongo = mongo;
    }

    int giveTasksTheirModels() {
        return convertSettings() + markKeys();
    }

    private int convertSettings() {
        List<Document> old =
                mongo.find(query(where(TASKS).exists(false)), Document.class, ModelSettingsDocument.COLLECTION);
        return old.stream().mapToInt(this::convert).sum();
    }

    private int convert(Document old) {
        Update update = new Update()
                .set(TASKS, tasksOf(old))
                .set("evaluate", "api")
                .set("prepare", "api")
                .inc(Versioned.FIELD, 1);
        List.of("provider", "mode", "tier", "smallModel", "largeModel", "briefs", "translate", "cvAdvice")
                .forEach(update::unset);
        return (int) mongo.updateFirst(
                        query(where("_id").is(old.get("_id")).and(TASKS).exists(false)),
                        update,
                        ModelSettingsDocument.COLLECTION)
                .getModifiedCount();
    }

    private static Document tasksOf(Document old) {
        Document tasks = new Document();
        if ("auto".equals(old.getString("mode"))) {
            Document preset = preset(old.getString("tier"));
            Stream.concat(SMALL_TASKS.stream(), LARGE_TASKS.stream()).forEach(task -> tasks.append(task, preset));
        } else {
            Document small = fixed(old.getString("provider"), old.getString("smallModel"));
            Document large = fixed(old.getString("provider"), old.getString("largeModel"));
            SMALL_TASKS.forEach(task -> tasks.append(task, small));
            LARGE_TASKS.forEach(task -> tasks.append(task, large));
        }
        switchOff(tasks, old.get("briefs"), "company_briefs");
        switchOff(tasks, old.get("translate"), "translation");
        switchOff(tasks, old.get("cvAdvice"), "cv_review", "cv_fit");
        return tasks;
    }

    /** @param stored absent in a document written before the switch existed, and then on */
    private static void switchOff(Document tasks, @Nullable Object stored, String... names) {
        if (Boolean.FALSE.equals(stored)) {
            Arrays.stream(names).forEach(name -> tasks.append(name, new Document("choice", "off")));
        }
    }

    private static Document preset(String tier) {
        return new Document("choice", "preset").append("tier", tier);
    }

    private static Document fixed(String provider, String model) {
        Document choice =
                new Document("choice", "fixed").append("provider", provider).append("model", model);
        String effort = DEFAULT_EFFORTS.get(model);
        return effort == null ? choice : choice.append("effort", effort);
    }

    private int markKeys() {
        Query unmarked = query(where(SHAPE).exists(false));
        if (!mongo.exists(unmarked, ModelKeyDocument.COLLECTION)) {
            return 0;
        }
        int added = storeBalanced();
        return added
                + (int) mongo.updateMulti(
                                unmarked,
                                new Update().set(SHAPE, TASK_SHAPE).inc(Versioned.FIELD, 1),
                                ModelKeyDocument.COLLECTION)
                        .getModifiedCount();
    }

    /** The settings an older server worked by with a key and nothing saved: it never stored them. */
    private int storeBalanced() {
        Document tasks = new Document();
        Stream.concat(SMALL_TASKS.stream(), LARGE_TASKS.stream())
                .forEach(task -> tasks.append(task, preset("balanced")));
        return mongo.upsert(
                                        query(where("_id").is(ModelSettingsDocument.ID)),
                                        new Update()
                                                .setOnInsert(TASKS, tasks)
                                                .setOnInsert("evaluate", "api")
                                                .setOnInsert("prepare", "api")
                                                .setOnInsert(
                                                        "limits",
                                                        new Document("vacanciesPerStage", 100)
                                                                .append(
                                                                        "costUsd",
                                                                        new Decimal128(new BigDecimal("0.00"))))
                                                .setOnInsert(Versioned.FIELD, 0L),
                                        ModelSettingsDocument.COLLECTION)
                                .getUpsertedId()
                        == null
                ? 0
                : 1;
    }
}
