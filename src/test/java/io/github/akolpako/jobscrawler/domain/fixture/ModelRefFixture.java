package io.github.akolpako.jobscrawler.domain.fixture;

import io.github.akolpako.jobscrawler.domain.model.ModelRef;
import io.github.akolpako.jobscrawler.domain.model.ProviderKind;

/** A model of Anthropic. */
public final class ModelRefFixture {

    private ModelRefFixture() {}

    public static ModelRef anthropic(String model) {
        return new ModelRef(ProviderKind.ANTHROPIC, model);
    }
}
