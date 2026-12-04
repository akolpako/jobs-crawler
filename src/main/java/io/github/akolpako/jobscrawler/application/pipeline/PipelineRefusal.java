package io.github.akolpako.jobscrawler.application.pipeline;

import io.github.akolpako.jobscrawler.domain.shared.MessageKey;
import java.util.Locale;

/** Refusals of the pipeline use cases. */
enum PipelineRefusal implements MessageKey {
    PERIOD_REVERSED;

    @Override
    public String key() {
        return "pipeline." + name().toLowerCase(Locale.ROOT);
    }
}
