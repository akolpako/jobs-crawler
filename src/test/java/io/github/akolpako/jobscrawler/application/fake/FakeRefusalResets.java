package io.github.akolpako.jobscrawler.application.fake;

import io.github.akolpako.jobscrawler.application.port.out.evaluation.RefusalResets;
import java.time.Instant;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import java.util.function.BinaryOperator;
import org.jspecify.annotations.Nullable;

/** The latest resets in memory, the later time kept as Mongo's {@code $max} keeps it. */
public final class FakeRefusalResets implements RefusalResets {

    private static final BinaryOperator<Instant> LATER = (stored, at) -> at.isAfter(stored) ? at : stored;

    private @Nullable Instant last;
    private final Map<String, Instant> byVacancy = new HashMap<>();

    @Override
    public void record(Instant at) {
        Instant stored = last;
        last = stored == null ? at : LATER.apply(stored, at);
    }

    @Override
    public void record(String vacancyId, Instant at) {
        byVacancy.merge(vacancyId, at, LATER);
    }

    @Override
    public Optional<Instant> last() {
        return Optional.ofNullable(last);
    }

    @Override
    public Map<String, Instant> byVacancy() {
        return Map.copyOf(byVacancy);
    }
}
