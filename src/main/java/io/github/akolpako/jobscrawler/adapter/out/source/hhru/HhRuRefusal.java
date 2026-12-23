package io.github.akolpako.jobscrawler.adapter.out.source.hhru;

import io.github.akolpako.jobscrawler.domain.shared.MessageKey;
import java.util.Locale;

/** Why hh.ru cannot search where it is asked to. */
enum HhRuRefusal implements MessageKey {
    NOT_A_REGION;

    @Override
    public String key() {
        return "source.hhru." + name().toLowerCase(Locale.ROOT);
    }
}
