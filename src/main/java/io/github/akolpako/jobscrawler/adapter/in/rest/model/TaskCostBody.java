package io.github.akolpako.jobscrawler.adapter.in.rest.model;

import io.github.akolpako.jobscrawler.adapter.in.rest.shared.KeysOf;
import io.github.akolpako.jobscrawler.domain.model.AiTask;
import java.math.BigDecimal;

/**
 * What a task costs with a model.
 *
 * @param usd dollars of a typical run
 */
record TaskCostBody(@KeysOf(AiTask.class) String task, BigDecimal usd) {}
