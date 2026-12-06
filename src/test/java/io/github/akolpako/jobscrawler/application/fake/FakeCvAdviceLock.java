package io.github.akolpako.jobscrawler.application.fake;

import io.github.akolpako.jobscrawler.application.port.out.cv.CvAdviceLock;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;

/** The locks of the targets in memory; {@link #expire()} plays every holder dying and its lock running out. */
public final class FakeCvAdviceLock implements CvAdviceLock {

    private final Map<String, Object> holders = new HashMap<>();

    @Override
    public synchronized Optional<Held> tryAcquire(String target) {
        if (holders.containsKey(target)) {
            return Optional.empty();
        }
        Object token = new Object();
        holders.put(target, token);
        return Optional.of(() -> release(target, token));
    }

    @Override
    public synchronized boolean held(String target) {
        return holders.containsKey(target);
    }

    public synchronized void expire() {
        holders.clear();
    }

    private synchronized void release(String target, Object token) {
        holders.remove(target, token);
    }
}
