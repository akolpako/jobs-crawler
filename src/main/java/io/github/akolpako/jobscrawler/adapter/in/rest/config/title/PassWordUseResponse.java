package io.github.akolpako.jobscrawler.adapter.in.rest.config.title;

import io.github.akolpako.jobscrawler.domain.config.PassWordUse;

/**
 * @param passed the titles that pass and have the word
 * @param unique of those, the titles no other pass word lets through
 */
record PassWordUseResponse(String word, int passed, int unique, TitleOutcomesResponse outcomes) {

    static PassWordUseResponse from(PassWordUse use) {
        return new PassWordUseResponse(
                use.word(), use.passed(), use.unique(), TitleOutcomesResponse.from(use.outcomes()));
    }
}
