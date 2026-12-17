package io.github.akolpako.jobscrawler.adapter.in.rest.evaluation;

import io.github.akolpako.jobscrawler.domain.model.TokenUsage;

/** The tokens of model calls. */
record CallTokensBody(long input, long output, long cacheWrite, long cacheRead) {

    static CallTokensBody from(TokenUsage usage) {
        return new CallTokensBody(usage.input(), usage.output(), usage.cacheWrite(), usage.cacheRead());
    }
}
