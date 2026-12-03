package io.github.akolpako.jobscrawler.application.fake;

import io.github.akolpako.jobscrawler.application.port.out.tracker.ApplicationRepository;
import io.github.akolpako.jobscrawler.application.port.out.tracker.ApplicationRepositoryContract;

class FakeApplicationRepositoryContractTest extends ApplicationRepositoryContract {

    private final FakeApplicationRepository repository = new FakeApplicationRepository();

    @Override
    protected ApplicationRepository repository() {
        return repository;
    }
}
