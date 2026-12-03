package io.github.akolpako.jobscrawler.application.port.out.config;

import java.util.Optional;

/**
 * The number of the last schema step the database went through, and the lock under which one instance runs the
 * steps while the others wait.
 */
public interface SchemaStore {

    /** 0 for a database that never recorded one: it was created before schema steps, or is empty. */
    int version();

    /** Moves the number up to {@code version}; a lower one leaves it as it is. */
    void record(int version);

    /**
     * Sets the number to {@code version}, lower ones included: the database now holds documents of that schema, such
     * as those of an imported archive, and goes through the steps after it.
     */
    void reset(int version);

    /** Takes the lock; empty when someone else holds it. */
    Optional<Held> tryLock();

    /** The lock taken by this caller. */
    interface Held {

        /** Gives the lock back; a second call does nothing. */
        void release();
    }
}
