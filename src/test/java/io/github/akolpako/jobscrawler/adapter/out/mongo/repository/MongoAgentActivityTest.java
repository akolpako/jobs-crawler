package io.github.akolpako.jobscrawler.adapter.out.mongo.repository;

import static org.assertj.core.api.Assertions.assertThat;

import io.github.akolpako.jobscrawler.adapter.out.mongo.MongoSliceTest;
import io.github.akolpako.jobscrawler.application.port.out.model.AgentActivity;
import io.github.akolpako.jobscrawler.application.port.out.model.AgentActivityContract;
import java.util.Collections;
import java.util.concurrent.Callable;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import org.bson.Document;
import org.junit.jupiter.api.RepeatedTest;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.mongodb.core.MongoOperations;

@MongoSliceTest
class MongoAgentActivityTest extends AgentActivityContract {

    private static final int INSTANCES = 8;

    @Autowired
    private MongoAgentActivity activity;

    @Autowired
    private MongoOperations mongo;

    @Override
    protected AgentActivity activity() {
        return activity;
    }

    @RepeatedTest(5)
    void used_byInstancesAtOnce_leavesOneDocumentAndNoError() throws Exception {
        usedAtOnce();

        assertThat(mongo.findAll(Document.class, MongoAgentActivity.COLLECTION)).hasSize(1);
        assertThat(activity.lastUse()).contains(FIRST);
    }

    private void usedAtOnce() throws InterruptedException, ExecutionException {
        CyclicBarrier start = new CyclicBarrier(INSTANCES);
        Callable<Void> use = () -> {
            start.await();
            new MongoAgentActivity(mongo).used(FIRST);
            return null;
        };
        try (ExecutorService instances = Executors.newFixedThreadPool(INSTANCES)) {
            for (Future<Void> used : instances.invokeAll(Collections.nCopies(INSTANCES, use))) {
                used.get();
            }
        }
    }
}
