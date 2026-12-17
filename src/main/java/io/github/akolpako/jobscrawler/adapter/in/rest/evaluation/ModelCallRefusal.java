package io.github.akolpako.jobscrawler.adapter.in.rest.evaluation;

import io.github.akolpako.jobscrawler.domain.shared.MessageKey;
import java.util.Locale;

/** Refusals of the journal of model calls. */
enum ModelCallRefusal implements MessageKey {
    ANSWER_GONE;

    @Override
    public String key() {
        return "model_call." + name().toLowerCase(Locale.ROOT);
    }
}
