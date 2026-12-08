package io.github.akolpako.jobscrawler.application.fake;

import io.github.akolpako.jobscrawler.application.port.out.config.SettingsRepository;
import io.github.akolpako.jobscrawler.domain.config.Settings;
import java.util.Optional;

public abstract class ForwardingSettingsRepository implements SettingsRepository {

    private final SettingsRepository delegate;

    protected ForwardingSettingsRepository(SettingsRepository delegate) {
        this.delegate = delegate;
    }

    @Override
    public Optional<Settings> find() {
        return delegate.find();
    }

    @Override
    public Settings save(Settings settings) {
        return delegate.save(settings);
    }
}
