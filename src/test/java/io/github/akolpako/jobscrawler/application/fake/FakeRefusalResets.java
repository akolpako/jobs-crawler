package io.github.akolpako.jobscrawler.application.fake;

import io.github.akolpako.jobscrawler.application.port.out.evaluation.RefusalResets;
import java.time.Instant;
import java.util.Optional;
import org.jspecify.annotations.Nullable;

/** The latest reset in a field, the later time kept as Mongo's {@code $max} keeps it. */
public final class FakeRefusalResets implements RefusalResets {

    private @Nullable Instant last;

    @Override
    public void record(Instant at) {
        Instant stored = last;
        if (stored == null || at.isAfter(stored)) {
            last = at;
        }
    }

    @Override
    public Optional<Instant> last() {
        return Optional.ofNullable(last);
    }
}
