package io.github.akolpako.jobscrawler.application.port.out.cv;

import java.util.Optional;

/**
 * The locks that let one call for recommendations go per target on all instances: {@code general} or a vacancy. A
 * lock is held until released, or, when its holder dies, for a short while after the holder stopped keeping it alive.
 */
public interface CvAdviceLock {

    /** Takes the lock of the target; empty when someone else holds it. */
    Optional<Held> tryAcquire(String target);

    /** Whether anyone holds the lock of the target now, this caller included. */
    boolean held(String target);

    /** A lock taken by this caller. */
    interface Held {

        /** Gives the lock back; a second call does nothing. */
        void release();
    }
}
