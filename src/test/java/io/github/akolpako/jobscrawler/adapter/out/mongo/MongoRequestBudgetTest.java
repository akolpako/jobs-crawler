package io.github.akolpako.jobscrawler.adapter.out.mongo;

import static org.assertj.core.api.Assertions.assertThat;

import io.github.akolpako.jobscrawler.EmbeddedMongoConfiguration;
import io.github.akolpako.jobscrawler.application.port.out.collect.RequestBudget;
import io.github.akolpako.jobscrawler.application.port.out.collect.RequestBudgetContract;
import java.time.Duration;
import java.time.Instant;
import java.util.Date;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.stream.IntStream;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.mongodb.test.autoconfigure.DataMongoTest;
import org.springframework.context.annotation.Import;
import org.springframework.data.mongodb.core.MongoOperations;
import org.springframework.data.mongodb.core.index.IndexInfo;

@DataMongoTest
@Import({EmbeddedMongoConfiguration.class, MongoIndexes.class, MongoRequestBudget.class, StoredDocuments.class})
class MongoRequestBudgetTest extends RequestBudgetContract {

    @Autowired
    private MongoRequestBudget budget;

    @Autowired
    private MongoOperations mongo;

    @Autowired
    private StoredDocuments documents;

    @Override
    protected RequestBudget budget() {
        return budget;
    }

    @Test
    void reserve_inParallel_grantsNoMoreThanLimit() throws Exception {
        List<Callable<Integer>> reservations = IntStream.range(0, 80)
                .<Callable<Integer>>mapToObj(i -> () -> budget.reserve("jobsch", DAY, 10, 400))
                .toList();

        int granted = sumOnEightThreads(reservations);

        assertThat(granted).isEqualTo(400);
    }

    private static int sumOnEightThreads(List<Callable<Integer>> reservations) throws InterruptedException {
        try (ExecutorService pool = Executors.newFixedThreadPool(8)) {
            List<Future<Integer>> results = pool.invokeAll(reservations);
            return results.stream().mapToInt(MongoRequestBudgetTest::get).sum();
        }
    }

    @Test
    void reserve_firstOfDay_storesDocumentAsInPlan() {
        budget.reserve("jobsch", DAY, 10, 400);

        documents
                .assertThat(MongoRequestBudget.COLLECTION, "jobsch:2026-11-14")
                .hasField("source", "jobsch")
                .hasField("day", "2026-11-14")
                .hasField("reserved", 10)
                .hasField("expireAt", Date.from(Instant.parse("2026-11-17T00:00:00Z")));
    }

    @Test
    void clear_nothingReserved_storesNoDocument() {
        budget.clear("jobsch", DAY);

        assertThat(mongo.getCollection(MongoRequestBudget.COLLECTION).countDocuments())
                .isZero();
    }

    @Test
    void indexes_onStart_expireBudgetDocuments() {
        List<IndexInfo> indexes = mongo.indexOps(MongoRequestBudget.COLLECTION).getIndexInfo();

        assertThat(indexes)
                .filteredOn(index -> index.getName().equals(MongoIndexes.BUDGET_EXPIRY_INDEX))
                .singleElement()
                .satisfies(index -> assertThat(index.getExpireAfter()).contains(Duration.ZERO))
                .satisfies(index -> assertThat(index.getIndexFields())
                        .singleElement()
                        .satisfies(field -> assertThat(field.getKey()).isEqualTo("expireAt")));
    }

    private static int get(Future<Integer> result) {
        try {
            return result.get();
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }
}
