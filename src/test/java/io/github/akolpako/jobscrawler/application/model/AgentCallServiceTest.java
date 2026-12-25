package io.github.akolpako.jobscrawler.application.model;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;

import io.github.akolpako.jobscrawler.application.fake.FakeAgentActivity;
import io.github.akolpako.jobscrawler.application.fake.ForwardingAgentActivity;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import org.junit.jupiter.api.Test;

class AgentCallServiceTest {

    private static final Instant NOW = Instant.parse("2026-12-02T09:00:00Z");
    private static final Clock CLOCK = Clock.fixed(NOW, ZoneOffset.UTC);

    private final FakeAgentActivity activity = new FakeAgentActivity();

    @Test
    void agentCalled_keepsTheTimeOfTheClock() {
        new AgentCallService(activity, CLOCK).agentCalled();

        assertThat(activity.lastUse()).contains(NOW);
    }

    @Test
    void agentCalled_writeFails_doesNotFailTheCall() {
        AgentCallService service = new AgentCallService(new Unwritable(), CLOCK);

        assertThatCode(service::agentCalled).doesNotThrowAnyException();
    }

    private static final class Unwritable extends ForwardingAgentActivity {

        private Unwritable() {
            super(new FakeAgentActivity());
        }

        @Override
        public void used(Instant at) {
            throw new IllegalStateException("The database does not answer");
        }
    }
}
