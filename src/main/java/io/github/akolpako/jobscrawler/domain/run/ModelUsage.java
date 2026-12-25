package io.github.akolpako.jobscrawler.domain.run;

import io.github.akolpako.jobscrawler.domain.model.ModelRef;
import io.github.akolpako.jobscrawler.domain.model.TokenUsage;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import org.jspecify.annotations.Nullable;

/**
 * What a run of the built-in evaluation used of one model.
 *
 * @param costUsd {@code null} when the server knows no price of the model
 */
public record ModelUsage(
        ModelRef model, TokenUsage tokens, @Nullable BigDecimal costUsd) {

    public ModelUsage {
        Objects.requireNonNull(model, "model");
        Objects.requireNonNull(tokens, "tokens");
    }

    /** The usage by model with one more call of {@code model}. */
    static List<ModelUsage> add(List<ModelUsage> usage, ModelRef model, TokenUsage tokens, @Nullable BigDecimal cost) {
        List<ModelUsage> changed = new ArrayList<>(usage);
        for (int i = 0; i < changed.size(); i++) {
            if (changed.get(i).model().equals(model)) {
                changed.set(i, changed.get(i).plus(tokens, cost));
                return changed;
            }
        }
        changed.add(new ModelUsage(model, tokens, cost));
        return changed;
    }

    /** The cost of the usage of every model together; {@code null} when one of them is unknown. */
    static @Nullable BigDecimal totalCostUsd(List<ModelUsage> usage) {
        BigDecimal total = BigDecimal.ZERO.setScale(2);
        for (ModelUsage used : usage) {
            BigDecimal cost = used.costUsd();
            if (cost == null) {
                return null;
            }
            total = total.add(cost);
        }
        return total;
    }

    /** The usage of the same model with one more call; the cost stays unknown once one call had no price. */
    public ModelUsage plus(TokenUsage more, @Nullable BigDecimal cost) {
        BigDecimal total = costUsd;
        return new ModelUsage(model, tokens.plus(more), total == null || cost == null ? null : total.add(cost));
    }
}
