package io.github.akolpako.jobscrawler.adapter.out.model;

import io.github.akolpako.jobscrawler.application.port.out.evaluation.TranslationCall;

/** The message of a translation call: the target language and the text of the vacancy. */
final class TranslationPrompt {

    private TranslationPrompt() {}

    static String text(TranslationCall call) {
        String language = call.language().key();
        return "Translate the text of this vacancy into the language " + language + " and call "
                + ModelEvaluation.SAVE_TRANSLATION + ". When the text is in " + language
                + " already, give sourceLanguage " + language + " and no text.\n\n" + call.text();
    }
}
