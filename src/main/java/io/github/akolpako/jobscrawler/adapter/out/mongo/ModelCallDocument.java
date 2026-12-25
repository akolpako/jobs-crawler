package io.github.akolpako.jobscrawler.adapter.out.mongo;

import io.github.akolpako.jobscrawler.application.port.in.evaluation.EvaluationStage;
import io.github.akolpako.jobscrawler.application.port.out.evaluation.CallCause;
import io.github.akolpako.jobscrawler.application.port.out.evaluation.CallError;
import io.github.akolpako.jobscrawler.application.port.out.evaluation.CallErrorKind;
import io.github.akolpako.jobscrawler.application.port.out.evaluation.CallOutcome;
import io.github.akolpako.jobscrawler.application.port.out.evaluation.InvalidPart;
import io.github.akolpako.jobscrawler.application.port.out.evaluation.ModelCall;
import io.github.akolpako.jobscrawler.application.port.out.evaluation.ModelCorrection;
import io.github.akolpako.jobscrawler.application.port.out.evaluation.PlacesOutcome;
import io.github.akolpako.jobscrawler.application.port.out.evaluation.RecordedCall;
import io.github.akolpako.jobscrawler.application.port.out.model.ProviderFailure;
import io.github.akolpako.jobscrawler.domain.model.Effort;
import io.github.akolpako.jobscrawler.domain.model.ProviderKind;
import io.github.akolpako.jobscrawler.domain.model.TokenUsage;
import java.math.BigDecimal;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import org.bson.types.Decimal128;
import org.jspecify.annotations.Nullable;
import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.mapping.Document;

/**
 * One call of a built-in run to a model and what the server made of its answer, written once. The answer itself, when
 * kept, is a {@link ModelAnswerDocument} of the same id.
 */
@Document(ModelCallDocument.COLLECTION)
public record ModelCallDocument(
        @Id String id,
        String runId,
        String stage,
        String batchId,
        int attempt,
        String cause,
        Instant at,
        long durationMs,
        String provider,
        String model,
        @Nullable String effort,
        TokensDocument tokens,
        @Nullable Decimal128 costUsd,
        @Nullable String stopReason,
        @Nullable String failure,
        List<String> asked,
        int returned,
        List<String> accepted,
        List<ErrorDocument> errors,
        List<String> missing,
        List<String> foreign,
        PlacesDocument places,
        @Nullable CorrectionDocument correction,
        boolean answerKept,
        Instant expireAt) {

    public static final String COLLECTION = "model_calls";

    /** How long a call stays in the journal. */
    public static final Duration KEPT = Duration.ofDays(180);

    public static ModelCallDocument from(String id, ModelCall call) {
        CallOutcome outcome = call.outcome();
        ProviderFailure failure = call.failure();
        ModelCorrection correction = call.correction();
        BigDecimal cost = call.costUsd();
        return new ModelCallDocument(
                id,
                call.runId(),
                Keys.of(call.stage()),
                call.batchId(),
                call.attempt(),
                Keys.of(call.cause()),
                call.at(),
                call.duration().toMillis(),
                Keys.of(call.provider()),
                call.model(),
                Keys.ofNullable(call.effort()),
                TokensDocument.from(call.usage()),
                cost == null ? null : new Decimal128(cost),
                call.stopReason(),
                failure == null ? null : Keys.of(failure),
                outcome.asked(),
                outcome.returned(),
                outcome.accepted(),
                outcome.errors().stream().map(ErrorDocument::from).toList(),
                outcome.missing(),
                outcome.foreign(),
                PlacesDocument.from(outcome.places()),
                correction == null ? null : new CorrectionDocument(correction.problem(), correction.only()),
                call.answer() != null,
                call.at().plus(KEPT));
    }

    /** The call as recorded, without its answer: that is in {@link ModelAnswerDocument}. */
    public RecordedCall toRecorded() {
        Decimal128 cost = costUsd;
        String failed = failure;
        CorrectionDocument corrected = correction;
        CallOutcome outcome = new CallOutcome(
                asked,
                returned,
                accepted,
                errors.stream().map(ErrorDocument::toError).toList(),
                missing,
                foreign,
                places.toOutcome());
        ModelCall call = new ModelCall(
                runId,
                Keys.parse(EvaluationStage.class, stage),
                batchId,
                attempt,
                Keys.parse(CallCause.class, cause),
                at,
                Duration.ofMillis(durationMs),
                Keys.parse(ProviderKind.class, provider),
                model,
                Keys.parseNullable(Effort.class, effort),
                tokens.toUsage(),
                cost == null ? null : cost.bigDecimalValue(),
                stopReason,
                failed == null ? null : Keys.parse(ProviderFailure.class, failed),
                outcome,
                corrected == null ? null : corrected.toCorrection(),
                null);
        return new RecordedCall(id, call, answerKept ? at.plus(ModelAnswerDocument.KEPT) : null);
    }

    /** The tokens of the call. */
    public record TokensDocument(long input, long output, long cacheWrite, long cacheRead) {

        static TokensDocument from(TokenUsage usage) {
            return new TokensDocument(usage.input(), usage.output(), usage.cacheWrite(), usage.cacheRead());
        }

        TokenUsage toUsage() {
            return new TokenUsage(input, output, cacheWrite, cacheRead, 0);
        }
    }

    /** A vacancy of the answer the server did not take. */
    public record ErrorDocument(String vacancyId, String kind, String problem) {

        static ErrorDocument from(CallError error) {
            return new ErrorDocument(error.vacancyId(), Keys.of(error.kind()), error.problem());
        }

        CallError toError() {
            return new CallError(vacancyId, Keys.parse(CallErrorKind.class, kind), problem);
        }
    }

    /** What the answer said about the places of the batch. */
    public record PlacesDocument(int asked, int answered, List<WrongPlaceDocument> wrong) {

        static PlacesDocument from(PlacesOutcome places) {
            return new PlacesDocument(
                    places.asked(),
                    places.answered(),
                    places.wrong().stream().map(WrongPlaceDocument::from).toList());
        }

        PlacesOutcome toOutcome() {
            return new PlacesOutcome(
                    asked,
                    answered,
                    wrong.stream().map(WrongPlaceDocument::toPart).toList());
        }
    }

    /** A spelling still without a right answer. */
    public record WrongPlaceDocument(String key, String problem) {

        static WrongPlaceDocument from(InvalidPart part) {
            return new WrongPlaceDocument(part.id(), part.problem());
        }

        InvalidPart toPart() {
            return new InvalidPart(key, problem);
        }
    }

    /** What the server asked the model to fix in this call; the answer it corrects is in the call before. */
    public record CorrectionDocument(
            String problem, @Nullable String only) {

        /** Without the corrected answer, which the journal does not repeat. */
        ModelCorrection toCorrection() {
            return new ModelCorrection("", problem, only);
        }
    }
}
