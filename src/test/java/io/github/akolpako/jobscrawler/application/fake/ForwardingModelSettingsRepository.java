package io.github.akolpako.jobscrawler.application.fake;

import io.github.akolpako.jobscrawler.application.port.out.model.ModelSettingsRepository;
import io.github.akolpako.jobscrawler.domain.model.AiSettings;
import java.util.Optional;

public abstract class ForwardingModelSettingsRepository implements ModelSettingsRepository {

    private final ModelSettingsRepository delegate;

    protected ForwardingModelSettingsRepository(ModelSettingsRepository delegate) {
        this.delegate = delegate;
    }

    @Override
    public Optional<AiSettings> find() {
        return delegate.find();
    }

    @Override
    public AiSettings save(AiSettings settings) {
        return delegate.save(settings);
    }
}
