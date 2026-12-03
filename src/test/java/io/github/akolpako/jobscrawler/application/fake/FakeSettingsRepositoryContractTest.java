package io.github.akolpako.jobscrawler.application.fake;

import io.github.akolpako.jobscrawler.application.port.out.config.SettingsRepository;
import io.github.akolpako.jobscrawler.application.port.out.config.SettingsRepositoryContract;

class FakeSettingsRepositoryContractTest extends SettingsRepositoryContract {

    private final FakeSettingsRepository repository = new FakeSettingsRepository();

    @Override
    protected SettingsRepository repository() {
        return repository;
    }
}
