package io.github.akolpako.jobscrawler.adapter.out.mongo.repository;

import io.github.akolpako.jobscrawler.adapter.out.mongo.MongoSliceTest;
import io.github.akolpako.jobscrawler.adapter.out.mongo.StoredDocuments;
import io.github.akolpako.jobscrawler.application.port.out.evaluation.RefusalResets;
import io.github.akolpako.jobscrawler.application.port.out.evaluation.RefusalResetsContract;
import java.util.Date;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

@MongoSliceTest
class MongoRefusalResetsTest extends RefusalResetsContract {

    @Autowired
    private MongoRefusalResets resets;

    @Autowired
    private StoredDocuments documents;

    @Override
    protected RefusalResets resets() {
        return resets;
    }

    @Test
    void record_first_storesTimeWithFirstVersion() {
        resets.record(LATE);

        documents
                .assertThat(MongoRefusalResets.COLLECTION, MongoRefusalResets.ID)
                .hasField("at", Date.from(LATE))
                .hasField("version", 1L);
    }

    @Test
    void record_again_bumpsVersion() {
        resets.record(EARLY);
        resets.record(LATE);

        documents
                .assertThat(MongoRefusalResets.COLLECTION, MongoRefusalResets.ID)
                .hasField("at", Date.from(LATE))
                .hasField("version", 2L);
    }

    @Test
    void record_vacancy_storesTimeUnderItsIdWithFirstVersion() {
        resets.record("vacancy-1", LATE);

        documents
                .assertThat(MongoRefusalResets.COLLECTION, "vacancy-1")
                .hasField("at", Date.from(LATE))
                .hasField("version", 1L);
    }
}
