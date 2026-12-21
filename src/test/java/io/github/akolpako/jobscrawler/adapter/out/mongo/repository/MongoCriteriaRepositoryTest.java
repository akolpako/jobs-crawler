package io.github.akolpako.jobscrawler.adapter.out.mongo.repository;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import io.github.akolpako.jobscrawler.adapter.out.mongo.CriteriaDocument;
import io.github.akolpako.jobscrawler.adapter.out.mongo.MongoSliceTest;
import io.github.akolpako.jobscrawler.adapter.out.mongo.StoredDocuments;
import io.github.akolpako.jobscrawler.application.port.out.evaluation.CriteriaRepository;
import io.github.akolpako.jobscrawler.application.port.out.evaluation.CriteriaRepositoryContract;
import io.github.akolpako.jobscrawler.domain.evaluation.CriteriaVersion;
import io.github.akolpako.jobscrawler.domain.fixture.CriteriaFixture;
import java.time.Instant;
import java.util.List;
import org.bson.Document;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.mongodb.core.MongoOperations;

@MongoSliceTest
class MongoCriteriaRepositoryTest extends CriteriaRepositoryContract {

    private static final CriteriaVersion VERSION =
            CriteriaFixture.create().firstVersion(Instant.parse("2026-11-14T10:00:00Z"));

    @Autowired
    private MongoCriteriaRepository repository;

    @Autowired
    private MongoOperations mongo;

    @Autowired
    private StoredDocuments documents;

    @Override
    protected CriteriaRepository repository() {
        return repository;
    }

    @Test
    void insert_version_storesItFlatWithVersionAsId() {
        repository.insert(VERSION);

        assertThat(mongo.getCollection(CriteriaDocument.COLLECTION).countDocuments())
                .isEqualTo(1);
        documents
                .assertThat(CriteriaDocument.COLLECTION, 1)
                .hasFields("createdAt", "hardRules", "plus", "minus", "notes")
                .hasNoFields("version", "active", "flagMinus", "hardFilters", "flags");
    }

    @Test
    void findActive_versionSavedBeforeHardRules_isRefused() {
        mongo.insert(Document.parse("""
                {"_id": 1, "createdAt": {"$date": "2026-11-14T10:00:00Z"}, "flagMinus": 2, "redFlagMinus": 2,
                 "hardFilters": [], "flags": [],
                 "plus": [{"n": 1, "text": "Lead scope", "weight": 1}],
                 "minus": [{"n": 1, "text": "Consulting", "weight": -1}, {"n": 2, "text": "Any flag", "weight": 0}],
                 "notes": ""}"""), CriteriaDocument.COLLECTION);

        assertThatThrownBy(repository::findActive)
                .isInstanceOf(IllegalStateException.class)
                .hasMessageStartingWith("Criteria version 1 has no hardRules");
    }

    @Test
    void findActive_hardRuleSavedBeforeCountries_readsThemEmpty() {
        mongo.insert(Document.parse("""
                {"_id": 1, "createdAt": {"$date": "2026-11-14T10:00:00Z"},
                 "hardRules": [{"key": "country", "label": "Country", "fail": "Office outside Switzerland"}],
                 "plus": [{"n": 1, "text": "Lead scope", "weight": 1}],
                 "minus": [{"n": 1, "text": "Consulting", "weight": -1}],
                 "notes": ""}"""), CriteriaDocument.COLLECTION);

        assertThat(repository.findActive())
                .get()
                .extracting(version -> version.criteria().hardRules().getFirst().countries())
                .isEqualTo(List.of());
    }

    @Test
    void insert_hardRuleWithoutCountries_storesNoCountries() {
        repository.insert(VERSION);

        documents.assertThat(CriteriaDocument.COLLECTION, 1).hasNoFields("hardRules[0].countries");
    }
}
