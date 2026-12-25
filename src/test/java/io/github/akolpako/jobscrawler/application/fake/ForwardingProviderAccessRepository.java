package io.github.akolpako.jobscrawler.application.fake;

import io.github.akolpako.jobscrawler.application.port.out.model.ProviderAccessRepository;
import io.github.akolpako.jobscrawler.domain.model.ModelKey;
import io.github.akolpako.jobscrawler.domain.model.ProviderKind;
import io.github.akolpako.jobscrawler.domain.model.UnreadableKey;
import java.util.Optional;

public abstract class ForwardingProviderAccessRepository implements ProviderAccessRepository {

    private final ProviderAccessRepository delegate;

    protected ForwardingProviderAccessRepository(ProviderAccessRepository delegate) {
        this.delegate = delegate;
    }

    @Override
    public Optional<ModelKey> find(ProviderKind provider) {
        return delegate.find(provider);
    }

    @Override
    public Optional<UnreadableKey> findUnreadable(ProviderKind provider) {
        return delegate.findUnreadable(provider);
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
