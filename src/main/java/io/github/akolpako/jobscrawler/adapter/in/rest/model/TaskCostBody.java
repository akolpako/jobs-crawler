package io.github.akolpako.jobscrawler.adapter.in.rest.model;

import io.github.akolpako.jobscrawler.adapter.in.rest.shared.KeysOf;
import io.github.akolpako.jobscrawler.domain.model.AiTask;
import java.math.BigDecimal;

/**
 * What a task costs with a model.
 *
 * @param usd dollars for what {@code costPer} of the task says, the same at every effort
 */
record TaskCostBody(@KeysOf(AiTask.class) String task, BigDecimal usd) {}
