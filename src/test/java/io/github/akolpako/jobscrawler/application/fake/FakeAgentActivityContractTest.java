package io.github.akolpako.jobscrawler.application.fake;

import io.github.akolpako.jobscrawler.application.port.out.model.AgentActivity;
import io.github.akolpako.jobscrawler.application.port.out.model.AgentActivityContract;

class FakeAgentActivityContractTest extends AgentActivityContract {

    private final FakeAgentActivity activity = new FakeAgentActivity();

    @Override
    protected AgentActivity activity() {
        return activity;
    }
}
