package io.github.akolpako.jobscrawler.adapter.out.mongo.lock;

import io.github.akolpako.jobscrawler.application.port.out.evaluation.EvaluateLock;
import java.util.Optional;
import org.springframework.stereotype.Component;

/** The lock of the built-in evaluation as the document {@value #NAME} of {@link ShedLocks}. */
@Component
public class MongoEvaluateLock implements EvaluateLock {

    static final String NAME = "evaluate";

    private final ShedLocks locks;

    public MongoEvaluateLock(ShedLocks locks) {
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
