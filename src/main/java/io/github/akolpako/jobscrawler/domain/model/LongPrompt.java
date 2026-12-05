package io.github.akolpako.jobscrawler.domain.model;

import java.util.Objects;

/** Higher prices of a call whose prompt is longer than {@code aboveTokens}, input of the cache included. */
public record LongPrompt(long aboveTokens, TokenPrice price) {

    public LongPrompt {
        Objects.requireNonNull(price, "price");
        if (aboveTokens < 1) {
            throw new IllegalArgumentException("aboveTokens is not positive: " + aboveTokens);
        }
    }
}
