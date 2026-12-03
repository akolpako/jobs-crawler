package io.github.akolpako.jobscrawler.application.fake;

import io.github.akolpako.jobscrawler.application.port.out.collect.LimitResets;
import io.github.akolpako.jobscrawler.application.port.out.collect.LimitResetsContract;

class FakeLimitResetsContractTest extends LimitResetsContract {

    private final FakeLimitResets resets = new FakeLimitResets();

    @Override
    protected LimitResets resets() {
        return resets;
    }
}
