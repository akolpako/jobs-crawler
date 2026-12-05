package io.github.akolpako.jobscrawler.adapter.out.model;

import org.jspecify.annotations.Nullable;

/**
 * The input of the tool {@code save_translation}: the fields of {@code vacancy_save_translation} but the target
 * language, which the call fixes. Whether the languages and the text fit is the use case's to judge.
 */
record TranslationAnswer(
        @Nullable String sourceLanguage, @Nullable String text) {

    String source() {
        return ReplyFields.nonBlank(sourceLanguage, "sourceLanguage");
    }
}
