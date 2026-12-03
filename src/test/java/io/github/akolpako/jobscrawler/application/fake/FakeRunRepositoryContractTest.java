package io.github.akolpako.jobscrawler.application.fake;

import io.github.akolpako.jobscrawler.application.port.out.run.RunRepository;
import io.github.akolpako.jobscrawler.application.port.out.run.RunRepositoryContract;

class FakeRunRepositoryContractTest extends RunRepositoryContract {

    private final FakeRunRepository repository = new FakeRunRepository();

    @Override
    protected RunRepository repository() {
        return repository;
    }
}
