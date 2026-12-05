package io.github.akolpako.jobscrawler.adapter.out.mongo;

import static org.assertj.core.api.Assertions.assertThat;

import io.github.akolpako.jobscrawler.EmbeddedMongoConfiguration;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.mongodb.test.autoconfigure.DataMongoTest;
import org.springframework.context.annotation.Import;

@DataMongoTest
@Import({EmbeddedMongoConfiguration.class, ShedLocks.class, MongoEvaluateLock.class, MongoCollectLock.class})
class MongoEvaluateLockTest {

    @Autowired
    private MongoEvaluateLock lock;

    @Autowired
    private MongoCollectLock collectLock;

    @Test
    void tryAcquire_held_isEmpty() {
        lock.tryAcquire();

        assertThat(lock.tryAcquire()).isEmpty();
    }

    @Test
    void tryAcquire_afterRelease_takesLock() {
        lock.tryAcquire().orElseThrow().release();

        assertThat(lock.tryAcquire()).isPresent();
    }

    @Test
    void held_taken_isTrue() {
        lock.tryAcquire();

        assertThat(lock.held()).isTrue();
    }

    @Test
    void tryAcquire_collectLockHeld_takesLock() {
        collectLock.tryAcquire();

        assertThat(lock.tryAcquire()).isPresent();
    }
}
