package io.github.akolpako.jobscrawler.application.fake;

import io.github.akolpako.jobscrawler.application.port.out.collect.CollectLock;
import io.github.akolpako.jobscrawler.application.port.out.collect.CollectLockContract;

class FakeCollectLockContractTest extends CollectLockContract {

    private final FakeCollectLock lock = new FakeCollectLock();

    @Override
    protected CollectLock lock() {
        return lock;
    }

    @Override
    protected void expireHeldLock() {
        lock.expire();
    }
}
