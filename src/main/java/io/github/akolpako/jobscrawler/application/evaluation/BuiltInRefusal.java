package io.github.akolpako.jobscrawler.application.evaluation;

import io.github.akolpako.jobscrawler.domain.shared.MessageKey;
import java.util.Locale;

/** Refusals of starting and stopping the built-in evaluation. */
public enum BuiltInRefusal implements MessageKey {
    NOTHING_WAITS,
    RUN_NOT_RUNNING;

    @Override
    public String key() {
        return "evaluation." + name().toLowerCase(Locale.ROOT);
    }
}
