package io.github.akolpako.jobscrawler.domain.cv;

import io.github.akolpako.jobscrawler.domain.shared.MessageKey;
import java.util.Locale;

/** Refusals of the uploaded CV and of the recommendations on it. */
public enum CvRefusal implements MessageKey {
    TOO_LARGE,
    FORMAT_UNSUPPORTED,
    ENCRYPTED,
    UNREADABLE,
    TOO_MANY_PAGES,
    CHANGED,
    MISSING,
    ADVICE_OFF,
    BY_AGENT,
    NO_TEXT,
    ADVICE_RUNNING,
    FIT_STATUS,
    ADVICE_REFUSED,
    MODEL_NAME;

    @Override
    public String key() {
        return "cv." + name().toLowerCase(Locale.ROOT);
    }
}
