package io.github.akolpako.jobscrawler.domain.cv;

import io.github.akolpako.jobscrawler.domain.shared.MessageKey;
import java.util.Locale;

/** Refusals of the uploaded CV. */
public enum CvRefusal implements MessageKey {
    TOO_LARGE,
    FORMAT_UNSUPPORTED,
    ENCRYPTED,
    UNREADABLE,
    TOO_MANY_PAGES,
    CHANGED,
    MISSING;

    @Override
    public String key() {
        return "cv." + name().toLowerCase(Locale.ROOT);
    }
}
