package io.github.akolpako.jobscrawler.application.fake;

import io.github.akolpako.jobscrawler.application.port.out.place.TownRepository;
import io.github.akolpako.jobscrawler.application.port.out.place.TownRepositoryContract;

class FakeTownRepositoryContractTest extends TownRepositoryContract {

    private final FakeTownRepository repository = new FakeTownRepository();

    @Override
    protected TownRepository repository() {
        return repository;
    }
}
