package io.github.akolpako.jobscrawler.application.port.in.model;

import io.github.akolpako.jobscrawler.domain.model.ProviderAccess;
import io.github.akolpako.jobscrawler.domain.model.ProviderKind;

/** Keeps the access to each provider. No answer carries a key itself. */
public interface ManageProvidersUseCase {

    /**
     * Asks the provider for its models and only then stores the access with that answer, so one the provider refuses is
     * never stored and one stored before stays as it was. When the provider cannot be asked, the access is stored
     * unchecked: an outage of the provider must not block the setup.
     *
     * @throws io.github.akolpako.jobscrawler.domain.shared.InvalidValueException when the provider refused the key
     */
    ProviderOption save(ProviderKind provider, ProviderAccess access);

    /**
     * Asks the provider for its models with the stored access and stores the outcome with them.
     *
     * @throws io.github.akolpako.jobscrawler.domain.shared.InvalidValueException when there is no key or the provider
     *     refused it
     * @throws ProviderUnreachableException when the provider could not be asked
     */
    ProviderOption check(ProviderKind provider);

    /**
     * Deletes the access; does nothing when there is none and no task uses the provider. A run already going keeps what
     * it started with.
     *
     * @param release whether the tasks on the provider lose their model with it: one that may be off is switched off,
     *                the others are left without a model
     * @throws ProviderInUseException when a saved choice uses the provider and {@code release} is false
     */
    void delete(ProviderKind provider, boolean release);
}
