package io.github.akolpako.jobscrawler.domain.fixture;

import io.github.akolpako.jobscrawler.domain.model.ModelRef;
import io.github.akolpako.jobscrawler.domain.model.ProviderKind;

/** A model of a provider. */
public final class ModelRefFixture {

    private ModelRefFixture() {}

    public static ModelRef openAi(String model) {
        return new ModelRef(ProviderKind.OPENAI, model);
    }

    public static ModelRef gemini(String model) {
        return new ModelRef(ProviderKind.GEMINI, model);
    }

    public static ModelRef anthropic(String model) {
        return new ModelRef(ProviderKind.ANTHROPIC, model);
    }
}
