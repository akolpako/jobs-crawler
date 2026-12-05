package io.github.akolpako.jobscrawler.application.port.out.evaluation;

import io.github.akolpako.jobscrawler.domain.model.ApiKey;
import io.github.akolpako.jobscrawler.domain.model.ProviderKind;
import java.util.Objects;

/**
 * Which model a call goes to and with which key.
 *
 * @param forcedToolChoice whether the model can be made to call the tool of its answer; one that thinks before it
 *     answers cannot, and is asked to call it instead
 */
public record ModelTarget(ProviderKind provider, ApiKey key, String model, boolean forcedToolChoice) {

    public ModelTarget {
        Objects.requireNonNull(provider, "provider");
        Objects.requireNonNull(key, "key");
        Objects.requireNonNull(model, "model");
    }
}
