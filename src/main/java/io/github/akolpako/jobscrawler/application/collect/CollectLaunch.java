package io.github.akolpako.jobscrawler.application.collect;

import io.github.akolpako.jobscrawler.application.port.out.collect.CollectLock;
import java.util.List;
import java.util.concurrent.Executor;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.atomic.AtomicInteger;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * The collections of one start on the executor: sources are different hosts and run in parallel. It holds the
 * collect lock until the last of them ends, including one the executor refused, and what follows them is done; with
 * nothing to launch it gives the lock back at once.
 */
final class CollectLaunch {

    private static final Logger log = LoggerFactory.getLogger(CollectLaunch.class);

    private final CollectLock.Held held;
    private final List<SourceCollection> collections;
    private final Runnable beforehand;
    private final Runnable afterwards;
    private final Executor executor;
    private final AtomicInteger unfinished;

    CollectLaunch(CollectLock.Held held, PreparedLaunch prepared, Executor executor) {
        this.held = held;
        this.collections = List.copyOf(prepared.collections());
        this.beforehand = prepared.beforehand();
        this.afterwards = prepared.afterwards();
        this.executor = executor;
        this.unfinished = new AtomicInteger(collections.size());
    }

    void start() {
        if (collections.isEmpty()) {
            held.release();
            return;
        }
        launchBeforehand();
        collections.forEach(this::launch);
    }

    /** It is no part of the runs: an executor too busy for it leaves it to the next launch. */
    private void launchBeforehand() {
        try {
            executor.execute(beforehand);
        } catch (RejectedExecutionException e) {
            log.warn("The executor did not take the work beside the collections", e);
        }
    }

    private void launch(SourceCollection collection) {
        try {
            executor.execute(() -> {
                try {
                    collection.run();
                } finally {
                    finished();
                }
            });
        } catch (RejectedExecutionException e) {
            try {
                collection.abort("The executor did not take the collection: " + e);
            } finally {
                finished();
            }
        }
    }

    private void finished() {
        if (unfinished.decrementAndGet() != 0) {
            return;
        }
        try {
            if (collections.stream().noneMatch(SourceCollection::stopAsked)) {
                afterwards.run();
            }
        } finally {
            held.release();
        }
    }
}
