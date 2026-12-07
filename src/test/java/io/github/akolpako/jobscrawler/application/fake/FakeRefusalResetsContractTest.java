package io.github.akolpako.jobscrawler.application.fake;

import io.github.akolpako.jobscrawler.application.port.out.evaluation.RefusalResets;
import io.github.akolpako.jobscrawler.application.port.out.evaluation.RefusalResetsContract;

class FakeRefusalResetsContractTest extends RefusalResetsContract {

    private final FakeRefusalResets resets = new FakeRefusalResets();

    @Override
    protected RefusalResets resets() {
        return resets;
    }
}
