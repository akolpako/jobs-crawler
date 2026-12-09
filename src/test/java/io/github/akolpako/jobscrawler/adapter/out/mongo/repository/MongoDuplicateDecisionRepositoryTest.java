package io.github.akolpako.jobscrawler.adapter.out.mongo.repository;

import static org.assertj.core.api.Assertions.assertThat;

import io.github.akolpako.jobscrawler.adapter.out.mongo.DuplicateDecisionDocument;
import io.github.akolpako.jobscrawler.adapter.out.mongo.MongoSliceTest;
import io.github.akolpako.jobscrawler.adapter.out.mongo.StoredDocumentAssert;
import io.github.akolpako.jobscrawler.adapter.out.mongo.schema.MongoIndexes;
import io.github.akolpako.jobscrawler.application.port.out.duplicate.DuplicateDecisionRepository;
import io.github.akolpako.jobscrawler.application.port.out.duplicate.DuplicateDecisionRepositoryContract;
import io.github.akolpako.jobscrawler.domain.duplicate.UserVerdict;
import io.github.akolpako.jobscrawler.domain.fixture.DuplicateDecisionFixture;
import java.util.List;
import org.bson.Document;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.mongodb.core.MongoOperations;
import org.springframework.data.mongodb.core.index.IndexField;
import org.springframework.data.mongodb.core.query.Query;

@MongoSliceTest
class MongoDuplicateDecisionRepositoryTest extends DuplicateDecisionRepositoryContract {

    @Autowired
    private MongoDuplicateDecisionRepository repository;

    @Autowired
    private MongoOperations mongo;

    @Override
    protected DuplicateDecisionRepository repository() {
        return repository;
    }

    private StoredDocumentAssert storedEntry() {
        return StoredDocumentAssert.assertThat(
                mongo.findOne(new Query(), Document.class, DuplicateDecisionDocument.COLLECTION));
    }

    @Test
    void insert_checked_storesTheEntryFlat() {
        repository.insert(DuplicateDecisionFixture.checked()
                .withPair("vacancy-2", "vacancy-1")
                .build());

        storedEntry()
                .hasField("by", "system")
                .hasField("runId", "run-1")
                .hasField("vacancyId", "vacancy-2")
                .hasField("otherId", "vacancy-1")
                .hasField("pairKey", "vacancy-1:vacancy-2")
                .hasField("verdict", "merged")
                .hasField("rule", "strong_text")
                .hasField("threshold", 0.9)
                .hasField("signals.containment", 0.95)
                .hasField("signals.words", List.of(400, 420))
                .hasField("signals.otherStatus", "open");
    }

    @Test
    void insert_userCall_storesNoSignals() {
        repository.insert(
                DuplicateDecisionFixture.byUser(UserVerdict.NOT_DUPLICATE).build());

        storedEntry()
                .hasField("by", "user")
                .hasField("verdict", "not_duplicate")
                .hasField("rule", "user")
                .hasNoFields("runId", "signals", "threshold");
    }

    @Test
    void indexes_pairInTime() {
        var indexes = mongo.indexOps(DuplicateDecisionDocument.COLLECTION).getIndexInfo();

        assertThat(indexes)
                .filteredOn(index -> index.getName().equals(MongoIndexes.DECISION_PAIR_INDEX))
                .singleElement()
                .extracting(index ->
                        index.getIndexFields().stream().map(IndexField::getKey).toList())
                .isEqualTo(List.of("pairKey", "at"));
    }
}
