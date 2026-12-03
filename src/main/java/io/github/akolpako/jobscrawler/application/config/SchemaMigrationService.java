package io.github.akolpako.jobscrawler.application.config;

import io.github.akolpako.jobscrawler.application.port.in.config.MigrateSchemaUseCase;
import io.github.akolpako.jobscrawler.application.port.out.config.SchemaStore;
import io.github.akolpako.jobscrawler.application.shared.Sleeper;
import java.time.Duration;
import java.util.List;
import java.util.Optional;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Runs the pending steps under the lock of the store. The number is read again once the lock is held, so that the
 * steps another instance ran meanwhile do not run twice. An instance that does not get the lock waits until the
 * number is current; the lock of a holder that died runs out on its own.
 */
public class SchemaMigrationService implements MigrateSchemaUseCase {

    static final Duration POLL = Duration.ofSeconds(1);
    /** Long enough for every step over a year of vacancies. */
    static final int MAX_POLLS = 600;

    private static final Logger log = LoggerFactory.getLogger(SchemaMigrationService.class);

    private final SchemaStore store;
    private final List<SchemaStep> steps;
    private final Sleeper sleeper;
    private final int latest;

    /**
     * @param steps numbered 1, 2, 3 without gaps, in order
     */
    public SchemaMigrationService(SchemaStore store, List<SchemaStep> steps, Sleeper sleeper) {
        this.store = store;
        this.steps = List.copyOf(steps);
        this.sleeper = sleeper;
        for (int i = 0; i < this.steps.size(); i++) {
            if (this.steps.get(i).number() != i + 1) {
                throw new IllegalArgumentException("Schema step " + (i + 1) + " is numbered "
                        + this.steps.get(i).number());
            }
        }
        this.latest = this.steps.size();
    }

    @Override
    public int migrate() {
        for (int polls = 0; ; polls++) {
            int stored = storedVersion();
            if (stored == latest) {
                return latest;
            }
            Optional<SchemaStore.Held> lock = store.tryLock();
            if (lock.isPresent()) {
                try {
                    runPending();
                    return latest;
                } finally {
                    lock.get().release();
                }
            }
            if (polls == MAX_POLLS) {
                throw new IllegalStateException("Another instance holds the schema lock and the database is still at "
                        + "schema " + stored + " of " + latest + " after " + POLL.multipliedBy(MAX_POLLS));
            }
            pause();
        }
    }

    private void runPending() {
        int stored = storedVersion();
        for (SchemaStep step : steps.subList(stored, latest)) {
            int changed = step.change().getAsInt();
            store.record(step.number());
            log.info("Schema step {} ({}): {} document(s) changed", step.number(), step.name(), changed);
        }
    }

    private int storedVersion() {
        int stored = store.version();
        if (stored > latest) {
            throw new IllegalStateException("The database is at schema " + stored + ", newer than this server's "
                    + latest + "; update the server");
        }
        return stored;
    }

    private void pause() {
        try {
            sleeper.sleep(POLL);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException("Interrupted while waiting for another instance to migrate the schema", e);
        }
    }
}
