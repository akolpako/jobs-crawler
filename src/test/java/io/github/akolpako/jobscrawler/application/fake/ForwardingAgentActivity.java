package io.github.akolpako.jobscrawler.application.fake;

import io.github.akolpako.jobscrawler.application.port.out.model.AgentActivity;
import java.time.Instant;
import java.util.Optional;

/** The base of an activity that misbehaves for one scenario. */
public class ForwardingAgentActivity implements AgentActivity {

    private final AgentActivity delegate;

    public ForwardingAgentActivity(AgentActivity delegate) {
        this.delegate = delegate;
    }

    @Override
    public void used(Instant at) {
        delegate.used(at);
    }

    @Override
    public Optional<Instant> lastUse() {
        return delegate.lastUse();
    }
}
