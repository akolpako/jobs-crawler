package io.github.akolpako.jobscrawler.application.port.out.evaluation;

import java.util.Optional;

/**
 * The lock that lets one run of the built-in evaluation go at a time on all instances. It is held until released,
 * or, when its holder dies, for a short while after the holder stopped keeping it alive.
 */
public interface EvaluateLock {

    /** Takes the lock; empty when someone else holds it. */
    Optional<Held> tryAcquire();

    /** Whether anyone holds the lock now, this caller included. */
    boolean held();

    /** The lock taken by this caller. */
    interface Held {

        /** Gives the lock back; a second call does nothing. */
        void release();
    }
}
