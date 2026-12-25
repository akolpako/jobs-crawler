package io.github.akolpako.jobscrawler.application.fake;

import io.github.akolpako.jobscrawler.application.port.out.model.ModelCatalog;
import io.github.akolpako.jobscrawler.domain.model.OfferedModel;
import io.github.akolpako.jobscrawler.domain.model.ProviderAccess;
import io.github.akolpako.jobscrawler.domain.model.ProviderKind;
import java.util.List;

public abstract class ForwardingModelCatalog implements ModelCatalog {

    private final ModelCatalog delegate;

    protected ForwardingModelCatalog(ModelCatalog delegate) {
        this.delegate = delegate;
    }

    @Override
    public List<OfferedModel> models(ProviderKind provider, ProviderAccess access) {
        return delegate.models(provider, access);
    }

    @Override
    public List<OfferedModel> modelsQuickly(ProviderKind provider, ProviderAccess access) {
        return delegate.modelsQuickly(provider, access);
    }
}
