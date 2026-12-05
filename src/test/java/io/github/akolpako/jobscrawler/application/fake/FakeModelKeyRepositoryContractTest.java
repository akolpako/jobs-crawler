package io.github.akolpako.jobscrawler.application.fake;

import io.github.akolpako.jobscrawler.application.port.out.model.ModelKeyRepository;
import io.github.akolpako.jobscrawler.application.port.out.model.ModelKeyRepositoryContract;

class FakeModelKeyRepositoryContractTest extends ModelKeyRepositoryContract {

    private final FakeModelKeyRepository repository = new FakeModelKeyRepository();

    @Override
    protected ModelKeyRepository repository() {
        return repository;
    }
}
