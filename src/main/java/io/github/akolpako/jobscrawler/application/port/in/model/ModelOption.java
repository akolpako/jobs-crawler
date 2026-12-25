package io.github.akolpako.jobscrawler.application.port.in.model;

import io.github.akolpako.jobscrawler.domain.model.AiTask;
import io.github.akolpako.jobscrawler.domain.model.Effort;
import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import org.jspecify.annotations.Nullable;

/**
 * One model to choose.
 *
 * @param efforts       the levels it can work at; empty when it has none or none are known
 * @param defaultEffort the level it works at when a request names none; {@code null} when that is not known
 * @param webSearch     {@code null} when the provider does not say
 * @param costs         dollars by task, each for the {@link TaskOption#costPer} of the task and the same at every effort;
 *                      without the tasks the server has no figure for, and empty without a price
 */
public record ModelOption(
        String id,
        String name,
        List<Effort> efforts,
        @Nullable Effort defaultEffort,
        @Nullable Boolean webSearch,
        Pricing pricing,
        Map<AiTask, BigDecimal> costs) {

    public ModelOption {
        Objects.requireNonNull(id, "id");
        Objects.requireNonNull(name, "name");
        Objects.requireNonNull(pricing, "pricing");
        efforts = List.copyOf(efforts);
        costs = Map.copyOf(costs);
    }
}
