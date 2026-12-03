package io.github.akolpako.jobscrawler.application.port.out.collect;

import java.time.Instant;
import java.util.Optional;

/** When each source's limits were last reset by hand, shared by all instances and kept across restarts. */
public interface LimitResets {

    /** Records a reset of {@code source} at {@code at}; an earlier time never replaces a later one. */
    void record(String source, Instant at);

    /** The latest reset of {@code source}; empty when its limits were never reset. */
    Optional<Instant> last(String source);
}
