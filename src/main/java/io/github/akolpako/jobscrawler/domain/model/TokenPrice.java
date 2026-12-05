package io.github.akolpako.jobscrawler.domain.model;

import java.math.BigDecimal;
import java.util.Objects;

/** Dollars per million tokens of each kind. */
public record TokenPrice(BigDecimal input, BigDecimal output, BigDecimal cacheWrite, BigDecimal cacheRead) {

    public TokenPrice {
        requirePrice(input, "input");
        requirePrice(output, "output");
        requirePrice(cacheWrite, "cacheWrite");
        requirePrice(cacheRead, "cacheRead");
    }

    private static void requirePrice(BigDecimal price, String field) {
        Objects.requireNonNull(price, field);
        if (price.signum() < 0) {
            throw new IllegalArgumentException(field + " is negative: " + price);
        }
    }
}
