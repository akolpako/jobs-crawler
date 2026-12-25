package io.github.akolpako.jobscrawler.application.fake;

import io.github.akolpako.jobscrawler.application.port.out.model.AgentActivity;
import java.time.Instant;
import java.util.Optional;
import org.jspecify.annotations.Nullable;

/** The kept time in a field, moved only by a use more than a minute later, as the Mongo upsert moves it. */
public final class FakeAgentActivity implements AgentActivity {

    private @Nullable Instant last;

    @Override
    public void used(Instant at) {
        if (last == null || at.isAfter(last.plusSeconds(60))) {
            last = at;
        }
    }

    @Override
    public Optional<Instant> lastUse() {
        return Optional.ofNullable(last);
    }
}
