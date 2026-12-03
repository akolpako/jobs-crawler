package io.github.akolpako.jobscrawler.application.fake;

import io.github.akolpako.jobscrawler.application.port.out.config.SourceConfigRepository;
import io.github.akolpako.jobscrawler.application.port.out.config.SourceConfigRepositoryContract;

class FakeSourceConfigRepositoryContractTest extends SourceConfigRepositoryContract {

    private final FakeSourceConfigRepository repository = new FakeSourceConfigRepository();

    @Override
    protected SourceConfigRepository repository() {
        return repository;
    }
}
