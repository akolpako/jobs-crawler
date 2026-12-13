package io.github.akolpako.jobscrawler.application.port.out.evaluation;

import java.time.Instant;
import java.util.Map;
import java.util.Optional;

/**
 * When the user last let the built-in evaluation take again the vacancies its runs gave up on, all of them or one:
 * runs started before that time no longer keep such a vacancy out. Shared by all instances and kept across restarts.
 */
public interface RefusalResets {

    /** Records a reset at {@code at}; an earlier time never replaces a later one. */
    void record(Instant at);

    /** The latest reset of all vacancies; empty when there was none. A reset of one vacancy does not count. */
    Optional<Instant> last();

    /** Records a reset of this one vacancy at {@code at}; an earlier time never replaces a later one. */
    void record(String vacancyId, Instant at);

    /** The latest reset of each vacancy that was reset on its own, by its id. */
    Map<String, Instant> byVacancy();
}
