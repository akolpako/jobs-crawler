package io.github.akolpako.jobscrawler.application.fake;

import io.github.akolpako.jobscrawler.application.port.out.model.ModelSettingsRepository;
import io.github.akolpako.jobscrawler.application.port.out.model.ModelSettingsRepositoryContract;

class FakeModelSettingsRepositoryContractTest extends ModelSettingsRepositoryContract {

    private final FakeModelSettingsRepository repository = new FakeModelSettingsRepository();

    @Override
    protected ModelSettingsRepository repository() {
        return repository;
    }
}
