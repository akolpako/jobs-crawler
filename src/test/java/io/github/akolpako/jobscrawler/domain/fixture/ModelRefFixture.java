package io.github.akolpako.jobscrawler.domain.fixture;

import io.github.akolpako.jobscrawler.domain.model.ModelRef;
import io.github.akolpako.jobscrawler.domain.model.ProviderKind;

/** A model of Anthropic. */
public final class ModelRefFixture {

    private ModelRefFixture() {}

    public static ModelRef openAi(String model) {
        return new ModelRef(ProviderKind.OPENAI, model);
    }

    public static ModelRef anthropic(String model) {
        return new ModelRef(ProviderKind.ANTHROPIC, model);
    }
}
