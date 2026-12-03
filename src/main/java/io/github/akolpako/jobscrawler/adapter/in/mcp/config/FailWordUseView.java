package io.github.akolpako.jobscrawler.adapter.in.mcp.config;

import io.github.akolpako.jobscrawler.domain.config.FailWordUse;

/**
 * @param rejected the titles with a pass word and no override that have the word
 * @param sole     of those, the titles without another fail word
 */
record FailWordUseView(String word, int rejected, int sole) {

    static FailWordUseView from(FailWordUse use) {
        return new FailWordUseView(use.word(), use.rejected(), use.sole());
    }
}
