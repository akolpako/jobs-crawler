package io.github.akolpako.jobscrawler.adapter.out.mongo.lock;

import io.github.akolpako.jobscrawler.application.port.out.cv.CvAdviceLock;
import java.util.Optional;
import org.springframework.stereotype.Component;

/** The locks of the calls for CV advice as the documents {@code cv-advice:<target>} of {@link ShedLocks}. */
@Component
class MongoCvAdviceLock implements CvAdviceLock {

    static final String PREFIX = "cv-advice:";

    private final ShedLocks locks;

    MongoCvAdviceLock(ShedLocks locks) {
        this.locks = locks;
    }

    @Override
    public Optional<Held> tryAcquire(String target) {
        return locks.tryAcquire(PREFIX + target).map(lock -> lock::release);
    }

    @Override
    public boolean held(String target) {
        return locks.held(PREFIX + target);
    }
}
