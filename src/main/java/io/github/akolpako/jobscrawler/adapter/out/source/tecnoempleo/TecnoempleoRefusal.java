package io.github.akolpako.jobscrawler.adapter.out.source.tecnoempleo;

import io.github.akolpako.jobscrawler.domain.shared.MessageKey;
import java.util.Locale;

/** Why Tecnoempleo cannot search where it is asked to. */
enum TecnoempleoRefusal implements MessageKey {
    NOT_A_PROVINCE;

    @Override
    public String key() {
        return "source.tecnoempleo." + name().toLowerCase(Locale.ROOT);
    }
}
