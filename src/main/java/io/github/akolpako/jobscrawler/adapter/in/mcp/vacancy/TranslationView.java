package io.github.akolpako.jobscrawler.adapter.in.mcp.vacancy;

import io.github.akolpako.jobscrawler.domain.vacancy.Translation;
import java.time.Instant;
import org.jspecify.annotations.Nullable;

/**
 * @param targetLanguage the language the text is translated into; {@code en} for translations stored before it was
 *                       recorded
 * @param text           {@code null} when the original is in the target language already
 */
record TranslationView(
        String sourceLanguage,
        String targetLanguage,
        @Nullable String text,
        Instant at) {

    static @Nullable TranslationView from(@Nullable Translation translation) {
        return translation == null
                ? null
                : new TranslationView(
                        translation.sourceLanguage(),
                        translation.targetLanguage().key(),
                        translation.text(),
                        translation.at());
    }
}
