package io.github.akolpako.jobscrawler.application.port.out.model;

import io.github.akolpako.jobscrawler.domain.model.OfferedModel;
import io.github.akolpako.jobscrawler.domain.model.ProviderAccess;
import io.github.akolpako.jobscrawler.domain.model.ProviderKind;
import java.util.List;

/** Asks a provider which models the user may use; this spends no tokens. */
public interface ModelCatalog {

    /**
     * Every model the provider offers for this access, retired ones left out.
     *
     * @throws ProviderException when the provider refuses the access or cannot be reached
     */
    List<OfferedModel> models(ProviderKind provider, ProviderAccess access);

    /**
     * The same list for a caller who waits for it: the provider is asked without a retry and given up after a short
     * time.
     *
     * @throws ProviderException as {@link #models} does
     */
    List<OfferedModel> modelsQuickly(ProviderKind provider, ProviderAccess access);
}
