package io.github.akolpako.jobscrawler.adapter.out.mongo.lock;

import com.mongodb.client.MongoDatabase;
import com.mongodb.client.model.Filters;
import java.time.Duration;
import java.util.Date;
import java.util.Optional;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.atomic.AtomicBoolean;
import net.javacrumbs.shedlock.core.ClockProvider;
import net.javacrumbs.shedlock.core.LockConfiguration;
import net.javacrumbs.shedlock.core.LockProvider;
import net.javacrumbs.shedlock.core.SimpleLock;
import net.javacrumbs.shedlock.provider.mongo.MongoLockProvider;
import net.javacrumbs.shedlock.support.KeepAliveLockProvider;
import org.springframework.beans.factory.DisposableBean;
import org.springframework.data.mongodb.MongoDatabaseFactory;
import org.springframework.stereotype.Component;

/**
 * Named locks shared by all instances, as documents of ShedLock's collection {@value #COLLECTION}. A holder keeps a
 * lock alive every half of {@link #LOCK_AT_MOST_FOR}; when the holder dies, the lock is free again at most that long
 * after its last renewal.
 */
@Component
public class ShedLocks implements DisposableBean {

    public static final String COLLECTION = "shedLock";
    static final Duration LOCK_AT_MOST_FOR = Duration.ofMinutes(2);

    private final ScheduledExecutorService keepAlive = Executors.newSingleThreadScheduledExecutor(task -> {
        Thread thread = new Thread(task, "lock-keep-alive");
        thread.setDaemon(true);
        return thread;
    });
    private final LockProvider locks;
    private final MongoDatabase database;

    public ShedLocks(MongoDatabaseFactory databases) {
        this.database = databases.getMongoDatabase();
        this.locks = new KeepAliveLockProvider(new MongoLockProvider(database), keepAlive);
    }

    /** Takes the lock {@code name}; empty when someone else holds it. */
    public Optional<Held> tryAcquire(String name) {
        return locks.lock(new LockConfiguration(ClockProvider.now(), name, LOCK_AT_MOST_FOR, Duration.ZERO))
                .map(Held::new);
    }

    /** The lock document's {@code lockUntil} is in the future: ShedLock moves it to now on release. */
    boolean held(String name) {
        Date now = Date.from(ClockProvider.now());
        return database.getCollection(COLLECTION)
                        .countDocuments(Filters.and(Filters.eq("_id", name), Filters.gt("lockUntil", now)))
                > 0;
    }

    @Override
    public void destroy() {
        keepAlive.shutdownNow();
    }

    /** A lock taken by this caller; a second release does nothing. */
    public static final class Held {

        private final SimpleLock lock;
        private final AtomicBoolean released = new AtomicBoolean();

        private Held(SimpleLock lock) {
            this.lock = lock;
        }

        public void release() {
            if (released.compareAndSet(false, true)) {
                lock.unlock();
            }
        }
    }
}
