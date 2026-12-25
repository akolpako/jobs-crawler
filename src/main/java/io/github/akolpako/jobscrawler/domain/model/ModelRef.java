package io.github.akolpako.jobscrawler.domain.model;

import java.util.Objects;

/** A model of a provider: two providers may give the same id to different models. */
public record ModelRef(ProviderKind provider, String model) {

    public ModelRef {
        Objects.requireNonNull(provider, "provider");
        Objects.requireNonNull(model, "model");
    }
}
