package io.github.akolpako.jobscrawler.application.fake;

import io.github.akolpako.jobscrawler.application.port.out.evaluation.EvaluateLock;
import java.util.Optional;

/** One lock in memory; {@link #expire()} plays the holder dying and the lock running out. */
public final class FakeEvaluateLock implements EvaluateLock {

    private Object holder;

    @Override
    public synchronized Optional<Held> tryAcquire() {
        if (holder != null) {
            return Optional.empty();
        }
        Object token = new Object();
        holder = token;
        return Optional.of(() -> release(token));
    }

    @Override
    public synchronized boolean held() {
        return holder != null;
    }

    public synchronized void expire() {
        holder = null;
    }

    private synchronized void release(Object token) {
        if (holder == token) {
            holder = null;
        }
    }
}
