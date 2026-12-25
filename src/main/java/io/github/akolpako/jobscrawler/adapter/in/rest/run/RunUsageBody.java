package io.github.akolpako.jobscrawler.adapter.in.rest.run;

import io.github.akolpako.jobscrawler.adapter.in.rest.shared.ApiKeys;
import io.github.akolpako.jobscrawler.adapter.in.rest.shared.KeysOf;
import io.github.akolpako.jobscrawler.domain.model.ProviderKind;
import io.github.akolpako.jobscrawler.domain.model.TokenUsage;
import io.github.akolpako.jobscrawler.domain.run.ModelUsage;
import java.math.BigDecimal;
import org.jspecify.annotations.Nullable;

/**
 * What a run used of one model.
 *
 * @param costUsd in dollars, by the prices the server knows; {@code null} when it knows none of the model
 */
record RunUsageBody(
        @KeysOf(ProviderKind.class) String provider,
        String model,
        long inputTokens,
        long outputTokens,
        long cacheWriteTokens,
        long cacheReadTokens,
        int webSearches,
        @Nullable BigDecimal costUsd) {

    static RunUsageBody from(ModelUsage usage) {
        TokenUsage tokens = usage.tokens();
        return new RunUsageBody(
                ApiKeys.of(usage.model().provider()),
                usage.model().model(),
                tokens.input(),
                tokens.output(),
                tokens.cacheWrite(),
                tokens.cacheRead(),
                tokens.webSearches(),
                usage.costUsd());
    }
}
