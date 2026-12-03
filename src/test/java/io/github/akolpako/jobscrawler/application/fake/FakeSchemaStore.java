package io.github.akolpako.jobscrawler.application.fake;

import io.github.akolpako.jobscrawler.application.port.out.config.SchemaStore;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/** The schema version and its lock in memory; {@link #recorded()} lists every number written, in order. */
public final class FakeSchemaStore implements SchemaStore {

    private final List<Integer> recorded = new ArrayList<>();
    private int version;
    private Object holder;

    public FakeSchemaStore() {}

    public FakeSchemaStore(int version) {
        this.version = version;
    }

    @Override
    public synchronized int version() {
        return version;
    }

    @Override
    public synchronized void record(int version) {
        recorded.add(version);
        this.version = Math.max(this.version, version);
    }

    @Override
    public synchronized void reset(int version) {
        recorded.add(version);
        this.version = version;
    }

    @Override
    public synchronized Optional<Held> tryLock() {
        if (holder != null) {
            return Optional.empty();
        }
        Object token = new Object();
        holder = token;
        return Optional.of(() -> release(token));
    }

    public synchronized List<Integer> recorded() {
        return List.copyOf(recorded);
    }

    private synchronized void release(Object token) {
        if (holder == token) {
            holder = null;
        }
    }
}
