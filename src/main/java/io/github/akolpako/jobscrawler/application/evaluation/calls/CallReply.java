package io.github.akolpako.jobscrawler.application.evaluation.calls;

import io.github.akolpako.jobscrawler.domain.model.TokenUsage;
import java.math.BigDecimal;
import java.time.Duration;
import org.jspecify.annotations.Nullable;

/** What came back from a call, before the server read the answer. */
record CallReply(
        Duration duration,
        TokenUsage usage,
        @Nullable BigDecimal costUsd,
        @Nullable String stopReason,
        String answer) {}
