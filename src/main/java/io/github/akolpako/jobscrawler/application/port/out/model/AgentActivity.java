package io.github.akolpako.jobscrawler.application.port.out.model;

import java.time.Instant;
import java.util.Optional;

/** When an agent last used the server, one time for all instances. */
public interface AgentActivity {

    /**
     * Keeps {@code at} unless the kept time is at most a minute older or is later, so a series of calls writes at
     * most once a minute.
     */
    void used(Instant at);

    Optional<Instant> lastUse();
}
