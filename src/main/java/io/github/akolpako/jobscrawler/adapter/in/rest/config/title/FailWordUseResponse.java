package io.github.akolpako.jobscrawler.adapter.in.rest.config.title;

import io.github.akolpako.jobscrawler.domain.config.FailWordUse;

/**
 * @param rejected the titles with a pass word and no override that have the word
 * @param sole     of those, the titles without another fail word
 */
record FailWordUseResponse(String word, int rejected, int sole) {

    static FailWordUseResponse from(FailWordUse use) {
        return new FailWordUseResponse(use.word(), use.rejected(), use.sole());
    }
}
