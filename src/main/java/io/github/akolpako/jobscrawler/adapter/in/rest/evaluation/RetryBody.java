package io.github.akolpako.jobscrawler.adapter.in.rest.evaluation;

import io.github.akolpako.jobscrawler.adapter.in.rest.shared.ApiKeys;
import io.github.akolpako.jobscrawler.adapter.in.rest.shared.KeysOf;
import io.github.akolpako.jobscrawler.application.port.in.evaluation.EvaluationStage;
import io.github.akolpako.jobscrawler.application.port.in.evaluation.Retries;
import io.github.akolpako.jobscrawler.application.port.out.evaluation.CallErrorKind;
import java.math.BigDecimal;
import org.jspecify.annotations.Nullable;

/**
 * The calls of one stage that asked again for one reason.
 *
 * @param costUsd {@code null} when none of them has a price
 */
record RetryBody(
        @KeysOf(EvaluationStage.class) String stage,
        @KeysOf(CallErrorKind.class) String reason,
        int calls,
        CallTokensBody tokens,
        @Nullable BigDecimal costUsd) {

    static RetryBody from(Retries retries) {
        return new RetryBody(
                ApiKeys.of(retries.stage()),
                ApiKeys.of(retries.reason()),
                retries.calls(),
                CallTokensBody.from(retries.tokens()),
                retries.costUsd());
    }
}
