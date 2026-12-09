package io.github.akolpako.jobscrawler.adapter.out.mongo.lock;

import static org.springframework.data.mongodb.core.query.Criteria.where;
import static org.springframework.data.mongodb.core.query.Query.query;

import io.github.akolpako.jobscrawler.adapter.out.mongo.MongoSliceTest;
import io.github.akolpako.jobscrawler.application.port.out.collect.CollectLock;
import io.github.akolpako.jobscrawler.application.port.out.collect.CollectLockContract;
import java.time.Instant;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.mongodb.core.MongoOperations;
import org.springframework.data.mongodb.core.query.Update;

@MongoSliceTest
class MongoCollectLockTest extends CollectLockContract {

    @Autowired
    private MongoCollectLock lock;

    @Autowired
    private MongoOperations mongo;

    @Override
    protected CollectLock lock() {
        return lock;
    }

    @Override
    protected void expireHeldLock() {
        mongo.updateFirst(
                query(where("_id").is(MongoCollectLock.NAME)),
                new Update().set("lockUntil", Instant.now().minusSeconds(1)),
                "shedLock");
    }
}
