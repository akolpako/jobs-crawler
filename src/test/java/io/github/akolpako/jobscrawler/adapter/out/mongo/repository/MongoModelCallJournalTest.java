package io.github.akolpako.jobscrawler.adapter.out.mongo.repository;

import static org.assertj.core.api.Assertions.assertThat;

import io.github.akolpako.jobscrawler.adapter.out.mongo.ModelAnswerDocument;
import io.github.akolpako.jobscrawler.adapter.out.mongo.ModelCallDocument;
import io.github.akolpako.jobscrawler.adapter.out.mongo.MongoSliceTest;
import io.github.akolpako.jobscrawler.adapter.out.mongo.StoredDocuments;
import io.github.akolpako.jobscrawler.adapter.out.mongo.schema.MongoIndexes;
import io.github.akolpako.jobscrawler.application.port.in.evaluation.EvaluationStage;
import io.github.akolpako.jobscrawler.application.port.out.evaluation.CallCause;
import io.github.akolpako.jobscrawler.application.port.out.evaluation.CallError;
import io.github.akolpako.jobscrawler.application.port.out.evaluation.CallErrorKind;
import io.github.akolpako.jobscrawler.application.port.out.evaluation.CallOutcome;
import io.github.akolpako.jobscrawler.application.port.out.evaluation.ModelCall;
import io.github.akolpako.jobscrawler.application.port.out.evaluation.PlacesOutcome;
import io.github.akolpako.jobscrawler.domain.fixture.ModelKeyFixture;
import io.github.akolpako.jobscrawler.domain.fixture.ModelTableFixture;
import io.github.akolpako.jobscrawler.domain.model.ProviderKind;
import io.github.akolpako.jobscrawler.domain.model.TokenUsage;
import java.math.BigDecimal;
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
        return new ModelCall(
                "run-1",
                EvaluationStage.FILTER,
                "batch-1",
                1,
                CallCause.FIRST,
                CALLED_AT,
                Duration.ofSeconds(3),
                ProviderKind.ANTHROPIC,
                ModelTableFixture.HAIKU,
                new TokenUsage(1_000, 200, 0, 0, 0),
                new BigDecimal("0.0002"),
                "end_turn",
                null,
                outcome,
                null,
                answer);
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
