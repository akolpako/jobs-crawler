package io.github.akolpako.jobscrawler.adapter.in.mcp.evaluation;

import io.github.akolpako.jobscrawler.domain.vacancy.Translation;
import org.jspecify.annotations.Nullable;

/**
 * That a vacancy of the batch has a translation or a same-language mark already, without its text: the rating agent
 * only needs to know not to translate it again.
 */
record BatchTranslationView(String sourceLanguage, String targetLanguage) {

    static @Nullable BatchTranslationView from(@Nullable Translation translation) {
        return translation == null
                ? null
                : new BatchTranslationView(
                        translation.sourceLanguage(),
                        translation.targetLanguage().key());
    }
}
