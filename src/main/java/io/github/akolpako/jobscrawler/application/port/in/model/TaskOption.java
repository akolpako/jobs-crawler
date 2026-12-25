package io.github.akolpako.jobscrawler.application.port.in.model;

import io.github.akolpako.jobscrawler.domain.model.AiTask;
import java.math.BigDecimal;
import java.util.Objects;
import org.jspecify.annotations.Nullable;

/**
 * How the cost of one AI task is given.
 *
 * @param costPer    what the costs of the models, or {@code stopsAtUsd}, are for; {@code null} when the server has no
 *                   figure for the task
 * @param stopsAtUsd dollars after which the task makes no further call; {@code null} when it has no such limit
 */
public record TaskOption(
        AiTask task, @Nullable CostUnit costPer, @Nullable BigDecimal stopsAtUsd) {

    public TaskOption {
        Objects.requireNonNull(task, "task");
    }
}
