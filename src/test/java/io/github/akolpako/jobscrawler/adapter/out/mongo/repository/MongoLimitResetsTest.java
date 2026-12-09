package io.github.akolpako.jobscrawler.adapter.out.mongo.repository;

import io.github.akolpako.jobscrawler.adapter.out.mongo.MongoSliceTest;
import io.github.akolpako.jobscrawler.adapter.out.mongo.StoredDocuments;
import io.github.akolpako.jobscrawler.application.port.out.collect.LimitResets;
import io.github.akolpako.jobscrawler.application.port.out.collect.LimitResetsContract;
import java.util.Date;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

@MongoSliceTest
class MongoLimitResetsTest extends LimitResetsContract {

    @Autowired
    private MongoLimitResets resets;

    @Autowired
    private StoredDocuments documents;

    @Override
    protected LimitResets resets() {
        return resets;
    }

    @Test
    void record_first_storesDocumentPerSource() {
        resets.record("linkedin", LATE);

        documents.assertThat(MongoLimitResets.COLLECTION, "linkedin").hasField("at", Date.from(LATE));
    }
}
