package io.github.akolpako.jobscrawler.adapter.out.mongo.repository;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.tuple;

import io.github.akolpako.jobscrawler.adapter.out.mongo.ModelAnswerDocument;
import io.github.akolpako.jobscrawler.adapter.out.mongo.ModelCallDocument;
import io.github.akolpako.jobscrawler.adapter.out.mongo.MongoSliceTest;
import io.github.akolpako.jobscrawler.adapter.out.mongo.StoredDocuments;
import io.github.akolpako.jobscrawler.adapter.out.mongo.schema.MongoIndexes;
import io.github.akolpako.jobscrawler.application.port.out.evaluation.CallCause;
import io.github.akolpako.jobscrawler.application.port.out.evaluation.CallError;
import io.github.akolpako.jobscrawler.application.port.out.evaluation.CallErrorKind;
import io.github.akolpako.jobscrawler.application.port.out.evaluation.CallOutcome;
import io.github.akolpako.jobscrawler.application.port.out.evaluation.ModelCall;
import io.github.akolpako.jobscrawler.application.port.out.evaluation.ModelCorrection;
import io.github.akolpako.jobscrawler.application.port.out.evaluation.PlacesOutcome;
import io.github.akolpako.jobscrawler.application.port.out.evaluation.RecordedCall;
import io.github.akolpako.jobscrawler.application.port.out.model.ProviderFailure;
import io.github.akolpako.jobscrawler.domain.fixture.ModelCallFixture;
import io.github.akolpako.jobscrawler.domain.fixture.ModelKeyFixture;
import java.time.Duration;
import java.time.Instant;
import java.util.Date;
import java.util.List;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.mongodb.core.MongoOperations;

@MongoSliceTest
class MongoModelCallJournalTest {

    private static final Instant CALLED_AT = Instant.parse("2026-11-14T08:00:00Z");
    private static final String ANSWER = "{\"verdicts\": []}";
    private static final CallOutcome ONE_PART_NOT_IN_SHAPE = new CallOutcome(
            List.of("vacancy-1", "vacancy-2"),
            2,
            List.of("vacancy-2"),
            List.of(new CallError("vacancy-1", CallErrorKind.PART_SHAPE, "Vacancy vacancy-1: no verdict")),
            List.of(),
            List.of(),
            PlacesOutcome.NONE);

    @Autowired
    private MongoModelCallJournal journal;

    @Autowired
    private MongoOperations mongo;

    @Autowired
    private StoredDocuments documents;

    private static ModelCall call(CallOutcome outcome, @Nullable String answer) {
        ModelCallFixture call = ModelCallFixture.create().withOutcome(outcome);
        return answer == null ? call.build() : call.withAnswer(answer).build();
    }

    private String idOfTheOnlyCall() {
        return journal.findByRun("run-1").getFirst().id();
    }

    @Test
    void record_partRefused_storesCallAndAnswer() {
        journal.record(call(ONE_PART_NOT_IN_SHAPE, ANSWER));

        documents
                .assertThatOnly(ModelCallDocument.COLLECTION)
                .hasField("runId", "run-1")
                .hasField("stage", "filter")
                .hasField("cause", "first")
                .hasField("provider", "anthropic")
                .hasField("stopReason", "end_turn")
                .hasField("errors[0].kind", "part_shape")
                .hasField("answerKept", true)
                .hasField("expireAt", Date.from(Instant.parse("2027-05-13T08:00:00Z")))
                .holdsNowhere(ModelKeyFixture.KEY);
        documents
                .assertThatOnly(ModelAnswerDocument.COLLECTION)
                .hasField("answer", ANSWER)
                .hasField("expireAt", Date.from(Instant.parse("2026-12-14T08:00:00Z")))
                .holdsNowhere(ModelKeyFixture.KEY);
    }

    @Test
    void record_withoutAnswer_storesNoAnswer() {
        journal.record(call(CallOutcome.unanswered(List.of("vacancy-1")), null));

        documents.assertThatOnly(ModelCallDocument.COLLECTION).hasField("answerKept", false);
        assertThat(mongo.getCollection(ModelAnswerDocument.COLLECTION).countDocuments())
                .isZero();
    }

    @Test
    void findByRun_twoCalls_givesThemEarliestFirstWithoutTheirAnswers() {
        ModelCall correction = ModelCallFixture.create()
                .withAttempt(2, CallCause.CORRECTION)
                .at(CALLED_AT.plusSeconds(5))
                .withCorrection(new ModelCorrection(ANSWER, "Vacancy vacancy-1: no verdict", "Only vacancy-1"))
                .build();
        journal.record(correction);
        journal.record(call(ONE_PART_NOT_IN_SHAPE, ANSWER));
        journal.record(ModelCallFixture.create().withRunId("run-2").build());

        assertThat(journal.findByRun("run-1"))
                .extracting(RecordedCall::call, RecordedCall::answerUntil)
                .containsExactly(
                        tuple(call(ONE_PART_NOT_IN_SHAPE, null), Instant.parse("2026-12-14T08:00:00Z")),
                        tuple(
                                ModelCallFixture.create()
                                        .withAttempt(2, CallCause.CORRECTION)
                                        .at(CALLED_AT.plusSeconds(5))
                                        .withCorrection(new ModelCorrection(
                                                "", "Vacancy vacancy-1: no verdict", "Only vacancy-1"))
                                        .build(),
                                null));
    }

    @Test
    void findByRun_failedCall_readsFailureAndNoPrice() {
        ModelCall failed =
                ModelCallFixture.create().failed(ProviderFailure.KEY_REJECTED).build();
        journal.record(failed);

        assertThat(journal.findByRun("run-1"))
                .singleElement()
                .extracting(RecordedCall::call)
                .isEqualTo(failed);
    }

    @Test
    void findByRun_runWithoutCalls_givesNone() {
        assertThat(journal.findByRun("run-1")).isEmpty();
    }

    @Test
    void findAnswer_kept_givesIt() {
        journal.record(call(ONE_PART_NOT_IN_SHAPE, ANSWER));

        assertThat(journal.findAnswer("run-1", idOfTheOnlyCall(), CALLED_AT)).contains(ANSWER);
    }

    @Test
    void findAnswer_timeRanOut_givesNone() {
        journal.record(call(ONE_PART_NOT_IN_SHAPE, ANSWER));

        assertThat(journal.findAnswer("run-1", idOfTheOnlyCall(), Instant.parse("2026-12-14T08:00:00Z")))
                .isEmpty();
    }

    @Test
    void findAnswer_callOfAnotherRun_givesNone() {
        journal.record(call(ONE_PART_NOT_IN_SHAPE, ANSWER));

        assertThat(journal.findAnswer("run-2", idOfTheOnlyCall(), CALLED_AT)).isEmpty();
    }

    @Test
    void findAnswer_noneKept_givesNone() {
        journal.record(call(CallOutcome.unanswered(List.of("vacancy-1")), null));

        assertThat(journal.findAnswer("run-1", idOfTheOnlyCall(), CALLED_AT)).isEmpty();
    }

    @ParameterizedTest
    @ValueSource(strings = {ModelCallDocument.COLLECTION, ModelAnswerDocument.COLLECTION})
    void indexes_onStart_expireDocuments(String collection) {
        assertThat(mongo.indexOps(collection).getIndexInfo())
                .filteredOn(index -> index.getName().equals(MongoIndexes.EXPIRY_INDEX))
                .singleElement()
                .satisfies(index -> assertThat(index.getExpireAfter()).contains(Duration.ZERO))
                .satisfies(index -> assertThat(index.getIndexFields())
                        .singleElement()
                        .satisfies(field -> assertThat(field.getKey()).isEqualTo("expireAt")));
    }
}
