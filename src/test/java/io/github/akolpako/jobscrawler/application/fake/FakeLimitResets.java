package io.github.akolpako.jobscrawler.application.fake;

import io.github.akolpako.jobscrawler.application.port.out.collect.LimitResets;
import java.time.Instant;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;

/** The latest reset of each source in a map, the later time kept as Mongo's {@code $max} keeps it. */
public final class FakeLimitResets implements LimitResets {

    private final Map<String, Instant> resets = new HashMap<>();

    @Override
    public void record(String source, Instant at) {
        resets.merge(source, at, (stored, given) -> given.isAfter(stored) ? given : stored);
    }

    @Override
    public Optional<Instant> last(String source) {
        return Optional.ofNullable(resets.get(source));
    }
}
