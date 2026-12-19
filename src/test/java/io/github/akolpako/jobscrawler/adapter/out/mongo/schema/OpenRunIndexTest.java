package io.github.akolpako.jobscrawler.adapter.out.mongo.schema;

import static org.assertj.core.api.Assertions.assertThat;

import io.github.akolpako.jobscrawler.adapter.out.mongo.MongoSliceTest;
import io.github.akolpako.jobscrawler.adapter.out.mongo.RunDocument;
import io.github.akolpako.jobscrawler.adapter.out.mongo.StoredDocuments;
import org.bson.Document;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.domain.Sort.Direction;
import org.springframework.data.mongodb.core.MongoOperations;
import org.springframework.data.mongodb.core.index.Index;
import org.springframework.data.mongodb.core.index.PartialIndexFilter;

@MongoSliceTest
class OpenRunIndexTest {

    @Autowired
    private OpenRunIndex openRuns;

    @Autowired
    private MongoOperations mongo;

    @Autowired
    private StoredDocuments documents;

    private void indexWithoutBuiltInRun() {
        mongo.indexOps(RunDocument.COLLECTION)
                .createIndex(new Index()
                        .on("stage", Direction.ASC)
                        .on("source", Direction.ASC)
                        .unique()
                        .partial(PartialIndexFilter.of(new Document("status", "running")))
                        .named(OpenRunIndex.WITHOUT_BUILT_IN_RUN));
    }

    @Test
    void create_indexWithoutBuiltInRunStored_replacesIt() {
        indexWithoutBuiltInRun();

        openRuns.create(RunDocument.COLLECTION);

        assertThat(documents.indexNames(RunDocument.COLLECTION))
                .contains(OpenRunIndex.NAME)
                .doesNotContain(OpenRunIndex.WITHOUT_BUILT_IN_RUN);
    }

    @Test
    void create_indexReplacedBefore_keepsIt() {
        openRuns.create(RunDocument.COLLECTION);

        openRuns.create(RunDocument.COLLECTION);

        assertThat(documents.indexNames(RunDocument.COLLECTION))
                .contains(OpenRunIndex.NAME)
                .doesNotContain(OpenRunIndex.WITHOUT_BUILT_IN_RUN);
    }
}
