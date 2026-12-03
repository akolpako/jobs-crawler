package io.github.akolpako.jobscrawler.application.port.out.collect;

import java.util.Optional;

/**
 * The lock that lets one instance collect at a time. It is held until released, or, when its holder dies,
 * for a short while after the holder stopped keeping it alive.
 */
public interface CollectLock {

    /** Takes the lock; empty when someone else holds it. */
    Optional<Held> tryAcquire();

    /** Whether anyone holds the lock now, this caller included: a collection is in progress. */
    boolean held();

    /** The lock taken by this caller. */
    interface Held {

        /** Gives the lock back; a second call does nothing. */
        void release();
    }
}
