package io.github.akolpako.jobscrawler.adapter.in.rest.evaluation;

import io.github.akolpako.jobscrawler.adapter.in.rest.shared.ApiKeys;
import io.github.akolpako.jobscrawler.adapter.in.rest.shared.KeysOf;
import io.github.akolpako.jobscrawler.application.port.in.evaluation.EvaluationStage;
import io.github.akolpako.jobscrawler.application.port.out.evaluation.CallCause;
import io.github.akolpako.jobscrawler.application.port.out.evaluation.CallOutcome;
import io.github.akolpako.jobscrawler.application.port.out.evaluation.ModelCall;
import io.github.akolpako.jobscrawler.application.port.out.evaluation.ModelCorrection;
import io.github.akolpako.jobscrawler.application.port.out.evaluation.RecordedCall;
import io.github.akolpako.jobscrawler.application.port.out.model.ProviderFailure;
import io.github.akolpako.jobscrawler.domain.model.ProviderKind;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import org.jspecify.annotations.Nullable;

/**
 * One call to the model on a batch.
 *
 * @param attempt     the number of the call on its batch, from 1
 * @param cause       why the batch was put to the model
 * @param costUsd     {@code null} when the model has no price
 * @param stopReason  as the provider gave it; {@code null} when the call brought no answer or the provider gave none
 * @param failure     why the call brought no answer; {@code null} when it brought one
 * @param asked       the vacancies still open when the call was made
 * @param returned    how many parts on vacancies the answer held
 * @param accepted    the vacancies the server stored from this answer
 * @param errors      the vacancies not taken and why
 * @param missing     the vacancies the answer gave nothing on
 * @param foreign     the vacancies the answer named that are not of the batch
 * @param correction  what the server asked to fix in this call; {@code null} on a call that fixes nothing
 * @param answerUntil until when the answer can be read; {@code null} when none was kept
 */
record ModelCallBody(
        String id,
        @KeysOf(EvaluationStage.class) String stage,
        String batchId,
        int attempt,
        @KeysOf(CallCause.class) String cause,
        Instant at,
        long durationMs,
        @KeysOf(ProviderKind.class) String provider,
        String model,
        CallTokensBody tokens,
        @Nullable BigDecimal costUsd,
        @Nullable String stopReason,
        @KeysOf(ProviderFailure.class) @Nullable String failure,
        List<String> asked,
        int returned,
        List<String> accepted,
        List<CallErrorBody> errors,
        List<String> missing,
        List<String> foreign,
        CallPlacesBody places,
        @Nullable CallCorrectionBody correction,
        @Nullable Instant answerUntil) {

    static ModelCallBody from(RecordedCall recorded) {
        ModelCall call = recorded.call();
        CallOutcome outcome = call.outcome();
        ModelCorrection correction = call.correction();
        return new ModelCallBody(
                recorded.id(),
                ApiKeys.of(call.stage()),
                call.batchId(),
                call.attempt(),
                ApiKeys.of(call.cause()),
                call.at(),
                call.duration().toMillis(),
                ApiKeys.of(call.provider()),
                call.model(),
                CallTokensBody.from(call.usage()),
                call.costUsd(),
                call.stopReason(),
                ApiKeys.ofNullable(call.failure()),
                outcome.asked(),
                outcome.returned(),
                outcome.accepted(),
                outcome.errors().stream().map(CallErrorBody::from).toList(),
                outcome.missing(),
                outcome.foreign(),
                CallPlacesBody.from(outcome.places()),
                correction == null ? null : CallCorrectionBody.from(correction),
                recorded.answerUntil());
    }
}
