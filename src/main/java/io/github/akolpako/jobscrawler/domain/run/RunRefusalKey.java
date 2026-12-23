package io.github.akolpako.jobscrawler.domain.run;

import io.github.akolpako.jobscrawler.domain.shared.MessageKey;
import java.util.Locale;

/** Refusals of a run; not to be confused with {@link RunRefusal}, a refusal of a source recorded in a run. */
public enum RunRefusalKey implements MessageKey {
    MODEL_TOO_LONG,
    ALREADY_FINISHED,
    LAUNCH_NOT_RUNNING;

    @Override
    public String key() {
        return "run." + name().toLowerCase(Locale.ROOT);
    }
}
