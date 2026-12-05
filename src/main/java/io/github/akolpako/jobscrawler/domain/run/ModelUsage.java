package io.github.akolpako.jobscrawler.domain.run;

import io.github.akolpako.jobscrawler.domain.model.TokenUsage;
import java.math.BigDecimal;
import java.util.Objects;
import org.jspecify.annotations.Nullable;

/**
 * What a run of the built-in evaluation used of one model.
 *
 * @param costUsd {@code null} when the server knows no price of the model
 */
public record ModelUsage(
        String model, TokenUsage tokens, @Nullable BigDecimal costUsd) {

    public ModelUsage {
        Objects.requireNonNull(model, "model");
        Objects.requireNonNull(tokens, "tokens");
    }

    /** The usage of the same model with one more call; the cost stays unknown once one call had no price. */
    public ModelUsage plus(TokenUsage more, @Nullable BigDecimal cost) {
        BigDecimal total = costUsd;
        return new ModelUsage(model, tokens.plus(more), total == null || cost == null ? null : total.add(cost));
    }
}
