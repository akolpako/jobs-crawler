package io.github.akolpako.jobscrawler.adapter.out.mongo.lock;

import io.github.akolpako.jobscrawler.application.port.out.collect.CollectLock;
import java.util.Optional;
import org.springframework.stereotype.Component;

/** The collect lock as the document {@value #NAME} of {@link ShedLocks}. */
@Component
public class MongoCollectLock implements CollectLock {

    static final String NAME = "collect";

    private final ShedLocks locks;

    public MongoCollectLock(ShedLocks locks) {
        this.locks = locks;
    }

    @Override
    public Optional<Held> tryAcquire() {
        return locks.tryAcquire(NAME).map(lock -> lock::release);
    }

    @Override
    public boolean held() {
        return locks.held(NAME);
    }
}
