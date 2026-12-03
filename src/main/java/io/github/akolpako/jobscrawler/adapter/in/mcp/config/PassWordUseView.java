package io.github.akolpako.jobscrawler.adapter.in.mcp.config;

import io.github.akolpako.jobscrawler.domain.config.PassWordUse;

/**
 * @param passed the titles that pass and have the word
 * @param unique of those, the titles no other pass word lets through
 */
record PassWordUseView(String word, int passed, int unique, TitleOutcomesView outcomes) {

    static PassWordUseView from(PassWordUse use) {
        return new PassWordUseView(use.word(), use.passed(), use.unique(), TitleOutcomesView.from(use.outcomes()));
    }
}
