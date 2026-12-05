package io.github.akolpako.jobscrawler.application.fake;

import io.github.akolpako.jobscrawler.application.port.out.model.ModelKeyRepository;
import io.github.akolpako.jobscrawler.domain.model.ModelKey;
import io.github.akolpako.jobscrawler.domain.model.ProviderKind;
import java.util.Optional;

public abstract class ForwardingModelKeyRepository implements ModelKeyRepository {

    private final ModelKeyRepository delegate;

    protected ForwardingModelKeyRepository(ModelKeyRepository delegate) {
        this.delegate = delegate;
    }

    @Override
    public Optional<ModelKey> find(ProviderKind provider) {
        return delegate.find(provider);
    }

    @Override
    public ModelKey save(ModelKey key) {
        return delegate.save(key);
    }

    @Override
    public void delete(ProviderKind provider) {
        delegate.delete(provider);
    }
}
