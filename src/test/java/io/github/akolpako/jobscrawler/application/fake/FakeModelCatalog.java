package io.github.akolpako.jobscrawler.application.fake;

import io.github.akolpako.jobscrawler.application.port.out.model.ModelCatalog;
import io.github.akolpako.jobscrawler.application.port.out.model.ProviderException;
import io.github.akolpako.jobscrawler.application.port.out.model.ProviderFailure;
import io.github.akolpako.jobscrawler.domain.model.ApiKey;
import io.github.akolpako.jobscrawler.domain.model.OfferedModel;
import io.github.akolpako.jobscrawler.domain.model.ProviderKind;
import java.util.ArrayList;
import java.util.List;
import org.jspecify.annotations.Nullable;

/**
 * A provider that offers the models it was given, or fails as it was told; it records the keys it was asked with, those
 * of a caller who waits apart.
 */
public final class FakeModelCatalog implements ModelCatalog {

    private List<OfferedModel> offered = List.of();
    private @Nullable ProviderFailure failure;
    private final List<ApiKey> asked = new ArrayList<>();
    private final List<ApiKey> askedQuickly = new ArrayList<>();

    public FakeModelCatalog offers(List<OfferedModel> models) {
        this.offered = List.copyOf(models);
        this.failure = null;
        return this;
    }

    public FakeModelCatalog failsWith(ProviderFailure failure) {
        this.failure = failure;
        return this;
    }

    public List<ApiKey> asked() {
        return List.copyOf(asked);
    }

    public List<ApiKey> askedQuickly() {
        return List.copyOf(askedQuickly);
    }

    @Override
    public List<OfferedModel> models(ProviderKind provider, ApiKey key) {
        asked.add(key);
        return answer();
    }

    @Override
    public List<OfferedModel> modelsQuickly(ProviderKind provider, ApiKey key) {
        askedQuickly.add(key);
        return answer();
    }

    private List<OfferedModel> answer() {
        ProviderFailure failing = failure;
        if (failing != null) {
            throw new ProviderException(failing, "Anthropic answered with " + failing);
        }
        return offered;
    }
}
