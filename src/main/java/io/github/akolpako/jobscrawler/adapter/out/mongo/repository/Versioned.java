package io.github.akolpako.jobscrawler.adapter.out.mongo.repository;

import io.github.akolpako.jobscrawler.application.port.out.shared.ConcurrentUpdateException;
import io.github.akolpako.jobscrawler.domain.shared.Message;
import org.jspecify.annotations.Nullable;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.data.mongodb.core.MongoOperations;

/**
 * Writes a document whose class has a {@code @Version} field. {@link MongoOperations#save} inserts it when
 * the version is {@code null}; otherwise it replaces the stored document only while that one still has the same
 * version, and either way returns a copy with the new version.
 */
public final class Versioned {

    /** The field every versioned collection has. */
    public static final String FIELD = "version";

    private Versioned() {}

    /**
     * @throws ConcurrentUpdateException when the stored document has another version or is gone
     */
    static <D> D replace(MongoOperations mongo, D document, Message changed) {
        try {
            return mongo.save(document);
        } catch (OptimisticLockingFailureException e) {
            throw new ConcurrentUpdateException(changed, e);
        }
    }

    /** For a domain object that must be stored already. */
    static long require(@Nullable Long version, String what) {
        if (version == null) {
            throw new IllegalArgumentException(what + " has no version: it is not stored yet");
        }
        return version;
    }
}
