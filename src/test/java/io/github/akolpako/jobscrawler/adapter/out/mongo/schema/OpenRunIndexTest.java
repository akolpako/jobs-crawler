package io.github.akolpako.jobscrawler.adapter.out.mongo.schema;

import static org.assertj.core.api.Assertions.assertThat;

import io.github.akolpako.jobscrawler.adapter.out.mongo.MongoSliceTest;
import io.github.akolpako.jobscrawler.adapter.out.mongo.RunDocument;
import java.util.List;
import org.bson.Document;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.domain.Sort.Direction;
import org.springframework.data.mongodb.core.MongoOperations;
import org.springframework.data.mongodb.core.index.Index;
import org.springframework.data.mongodb.core.index.IndexInfo;
import org.springframework.data.mongodb.core.index.PartialIndexFilter;

@MongoSliceTest
class OpenRunIndexTest {

    @Autowired
    private OpenRunIndex openRuns;

    @Autowired
    private MongoOperations mongo;

    private void indexWithoutBuiltInRun() {
        mongo.indexOps(RunDocument.COLLECTION)
                .createIndex(new Index()
                        .on("stage", Direction.ASC)
                        .on("source", Direction.ASC)
                        .unique()
                        .partial(PartialIndexFilter.of(new Document("status", "running")))
                        .named(OpenRunIndex.WITHOUT_BUILT_IN_RUN));
    }

    private List<String> indexNames() {
        return mongo.indexOps(RunDocument.COLLECTION).getIndexInfo().stream()
                .map(IndexInfo::getName)
                .toList();
    }

    @Test
    void create_indexWithoutBuiltInRunStored_replacesIt() {
        indexWithoutBuiltInRun();

        openRuns.create(RunDocument.COLLECTION);

        assertThat(indexNames()).contains(OpenRunIndex.NAME).doesNotContain(OpenRunIndex.WITHOUT_BUILT_IN_RUN);
    }

    @Test
    void create_indexReplacedBefore_keepsIt() {
        openRuns.create(RunDocument.COLLECTION);

        openRuns.create(RunDocument.COLLECTION);

        assertThat(indexNames()).contains(OpenRunIndex.NAME).doesNotContain(OpenRunIndex.WITHOUT_BUILT_IN_RUN);
    }
}
