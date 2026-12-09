package io.github.akolpako.jobscrawler.adapter.out.mongo.schema;

import io.github.akolpako.jobscrawler.adapter.out.mongo.RunDocument;
import org.bson.Document;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.core.annotation.Order;
import org.springframework.data.domain.Sort.Direction;
import org.springframework.data.mongodb.core.MongoOperations;
import org.springframework.data.mongodb.core.index.Index;
import org.springframework.data.mongodb.core.index.PartialIndexFilter;
import org.springframework.stereotype.Component;

/**
 * The unique index that keeps one running run per stage and source on all instances. It is created after
 * the startup closed the collect runs a stopped server left {@code running} (order 0, {@code InterruptedRunsRecovery}):
 * created earlier, those could break it.
 */
@Component
@Order(OpenRunIndex.ORDER)
public class OpenRunIndex implements ApplicationRunner {

    static final int ORDER = 1;
    public static final String NAME = "open_stage_source";

    private final MongoOperations mongo;

    OpenRunIndex(MongoOperations mongo) {
        this.mongo = mongo;
    }

    @Override
    public void run(ApplicationArguments args) {
        create(RunDocument.COLLECTION);
    }

    /** Creates the index on {@code collection}, the runs or the runs an import stages. */
    public void create(String collection) {
        mongo.indexOps(collection)
                .createIndex(new Index()
                        .on("stage", Direction.ASC)
                        .on("source", Direction.ASC)
                        .unique()
                        .partial(PartialIndexFilter.of(new Document("status", "running")))
                        .named(NAME));
    }
}
