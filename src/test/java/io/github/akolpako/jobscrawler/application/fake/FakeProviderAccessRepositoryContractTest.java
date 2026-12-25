package io.github.akolpako.jobscrawler.application.fake;

import io.github.akolpako.jobscrawler.application.port.out.model.ProviderAccessRepository;
import io.github.akolpako.jobscrawler.application.port.out.model.ProviderAccessRepositoryContract;

class FakeProviderAccessRepositoryContractTest extends ProviderAccessRepositoryContract {

    private final FakeProviderAccessRepository repository = new FakeProviderAccessRepository();

    @Override
    protected ProviderAccessRepository repository() {
        return repository;
    }
}
