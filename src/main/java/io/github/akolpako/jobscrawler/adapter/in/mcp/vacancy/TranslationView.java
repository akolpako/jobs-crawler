package io.github.akolpako.jobscrawler.adapter.in.mcp.vacancy;

import io.github.akolpako.jobscrawler.domain.vacancy.Translation;
import java.time.Instant;
import org.jspecify.annotations.Nullable;

/** @param text {@code null} when the original is in English */
record TranslationView(String sourceLanguage, @Nullable String text, Instant at) {

    static @Nullable TranslationView from(@Nullable Translation translation) {
        return translation == null
                ? null
                : new TranslationView(translation.sourceLanguage(), translation.text(), translation.at());
    }
}
