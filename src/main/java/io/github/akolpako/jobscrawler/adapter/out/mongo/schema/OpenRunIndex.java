package io.github.akolpako.jobscrawler.adapter.out.mongo.schema;

import io.github.akolpako.jobscrawler.adapter.out.mongo.RunDocument;
import org.bson.Document;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.core.annotation.Order;
import org.springframework.data.domain.Sort.Direction;
import org.springframework.data.mongodb.core.MongoOperations;
import org.springframework.data.mongodb.core.index.Index;
import org.springframework.data.mongodb.core.index.IndexOperations;
import org.springframework.data.mongodb.core.index.PartialIndexFilter;
import org.springframework.stereotype.Component;

/**
 * The unique index that keeps one running run per stage, source and built-in run on all instances: a stage of the
 * evaluation may have the agent's record and the record of the built-in run going at once. It is created after
 * the startup closed the collect runs a stopped server left {@code running} (order 0, {@code InterruptedRunsRecovery}):
 * created earlier, those could break it.
 */
@Component
@Order(OpenRunIndex.ORDER)
public class OpenRunIndex implements ApplicationRunner {

    static final int ORDER = 1;
    public static final String NAME = "open_stage_source_builtInRun";

    /** The index before the records of the built-in run had their own key; it would refuse the agent's record. */
    static final String WITHOUT_BUILT_IN_RUN = "open_stage_source";

    private final MongoOperations mongo;

    OpenRunIndex(MongoOperations mongo) {
        this.mongo = mongo;
    }

    @Override
    public void run(ApplicationArguments args) {
        create(RunDocument.COLLECTION);
    }

    /**
     * Creates the index on {@code collection}, the runs or the runs an import stages, and then drops the one it
     * replaces, so a running run stays unique all the time.
     */
    public void create(String collection) {
        IndexOperations indexes = mongo.indexOps(collection);
        indexes.createIndex(new Index()
                .on("stage", Direction.ASC)
                .on("source", Direction.ASC)
                .on("builtInRunId", Direction.ASC)
                .unique()
                .partial(PartialIndexFilter.of(new Document("status", "running")))
                .named(NAME));
        boolean replaced =
                indexes.getIndexInfo().stream().anyMatch(index -> WITHOUT_BUILT_IN_RUN.equals(index.getName()));
        if (replaced) {
            indexes.dropIndex(WITHOUT_BUILT_IN_RUN);
        }
    }
}
