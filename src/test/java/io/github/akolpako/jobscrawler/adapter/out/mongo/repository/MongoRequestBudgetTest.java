package io.github.akolpako.jobscrawler.adapter.out.mongo.repository;

import static org.assertj.core.api.Assertions.assertThat;

import io.github.akolpako.jobscrawler.adapter.out.mongo.MongoSliceTest;
import io.github.akolpako.jobscrawler.adapter.out.mongo.StoredDocuments;
import io.github.akolpako.jobscrawler.adapter.out.mongo.schema.MongoIndexes;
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
import org.springframework.data.mongodb.core.MongoOperations;
import org.springframework.data.mongodb.core.index.IndexInfo;

@MongoSliceTest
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

    @Test
    void reserveAndGiveBack_inParallel_keepReservedWithinLimit() throws Exception {
        List<Callable<Integer>> runs = IntStream.range(0, 80)
                .mapToObj(i -> reservingTenAndReturningFour())
                .toList();

        int kept = sumOnEightThreads(runs);

        assertThat(budget.reserved("jobsch", DAY)).isEqualTo(kept).isBetween(1, 400);
    }

    private Callable<Integer> reservingTenAndReturningFour() {
        return () -> {
            int granted = budget.reserve("jobsch", DAY, 10, 400);
            int unused = Math.min(4, granted);
            if (unused > 0) {
                budget.giveBack("jobsch", DAY, unused);
            }
            return granted - unused;
        };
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
    void giveBack_nothingReserved_storesNoDocument() {
        budget.giveBack("jobsch", DAY, 10);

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
