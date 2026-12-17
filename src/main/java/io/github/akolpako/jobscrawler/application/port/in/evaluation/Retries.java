package io.github.akolpako.jobscrawler.application.port.in.evaluation;

import io.github.akolpako.jobscrawler.application.port.out.evaluation.CallErrorKind;
import io.github.akolpako.jobscrawler.domain.model.TokenUsage;
import java.math.BigDecimal;
import java.util.Objects;
import org.jspecify.annotations.Nullable;

/**
 * What a run spent on asking again at one stage for one reason. A call with several reasons counts under each of them,
 * so the sums over the reasons can exceed those of the calls.
 *
 * @param tokens  of those calls, web searches not counted
 * @param costUsd {@code null} when none of those calls has a price
 */
public record Retries(
        EvaluationStage stage,
        CallErrorKind reason,
        int calls,
        TokenUsage tokens,
        @Nullable BigDecimal costUsd) {

    public Retries {
        Objects.requireNonNull(stage, "stage");
        Objects.requireNonNull(reason, "reason");
        Objects.requireNonNull(tokens, "tokens");
    }
}
