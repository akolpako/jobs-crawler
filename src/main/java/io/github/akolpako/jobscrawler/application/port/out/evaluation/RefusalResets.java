package io.github.akolpako.jobscrawler.application.port.out.evaluation;

import java.time.Instant;
import java.util.Optional;

/**
 * When the user last let the built-in evaluation take again the vacancies its runs gave up on: runs started before
 * that time no longer keep a vacancy out. Shared by all instances and kept across restarts.
 */
public interface RefusalResets {

    /** Records a reset at {@code at}; an earlier time never replaces a later one. */
    void record(Instant at);

    /** The latest reset; empty when there was none. */
    Optional<Instant> last();
}
