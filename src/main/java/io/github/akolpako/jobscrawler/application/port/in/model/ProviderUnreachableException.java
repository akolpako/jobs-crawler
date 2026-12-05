package io.github.akolpako.jobscrawler.application.port.in.model;

import io.github.akolpako.jobscrawler.domain.model.ModelRefusal;
import io.github.akolpako.jobscrawler.domain.model.ProviderKind;
import io.github.akolpako.jobscrawler.domain.shared.LocalizedException;

/** The provider could not be asked now: the network, an overload or a limit of requests. Try again later. */
public class ProviderUnreachableException extends LocalizedException {

    public ProviderUnreachableException(ProviderKind provider, Throwable cause) {
        super(ModelRefusal.PROVIDER_UNREACHABLE.with(provider.display()), cause);
    }
}
