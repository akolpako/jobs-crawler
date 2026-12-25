package io.github.akolpako.jobscrawler.application.evaluation;

import io.github.akolpako.jobscrawler.domain.shared.MessageKey;
import java.util.Locale;

/** Refusals of starting and stopping the built-in evaluation and of resetting its skipped vacancies. */
public enum BuiltInRefusal implements MessageKey {
    BY_AGENT,
    NOTHING_WAITS,
    RUN_NOT_RUNNING,
    RESET_WHILE_RUNNING,
    NOT_SKIPPED;

    @Override
    public String key() {
        return "evaluation." + name().toLowerCase(Locale.ROOT);
    }
}
