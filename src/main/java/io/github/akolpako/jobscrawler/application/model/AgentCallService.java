package io.github.akolpako.jobscrawler.application.model;

import io.github.akolpako.jobscrawler.application.port.in.model.RecordAgentCallUseCase;
import io.github.akolpako.jobscrawler.application.port.out.model.AgentActivity;
import java.time.Clock;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public class AgentCallService implements RecordAgentCallUseCase {

    private static final Logger log = LoggerFactory.getLogger(AgentCallService.class);

    private final AgentActivity activity;
    private final Clock clock;

    public AgentCallService(AgentActivity activity, Clock clock) {
        this.activity = activity;
        this.clock = clock;
    }

    @Override
    public void agentCalled() {
        try {
            activity.used(clock.instant());
        } catch (RuntimeException e) {
            log.warn("Could not record the last call of an agent", e);
        }
    }
}
