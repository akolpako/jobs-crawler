package io.github.akolpako.jobscrawler.adapter.out.mongo.repository;

import io.github.akolpako.jobscrawler.adapter.out.mongo.MongoSliceTest;
import io.github.akolpako.jobscrawler.adapter.out.mongo.StoredDocuments;
import io.github.akolpako.jobscrawler.adapter.out.mongo.TownDocument;
import io.github.akolpako.jobscrawler.adapter.out.mongo.TownFileDocument;
import io.github.akolpako.jobscrawler.application.port.out.place.TownRepository;
import io.github.akolpako.jobscrawler.application.port.out.place.TownRepositoryContract;
import io.github.akolpako.jobscrawler.domain.fixture.TownFixture;
import io.github.akolpako.jobscrawler.domain.place.TownFile;
import java.time.Instant;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

@MongoSliceTest
class MongoTownRepositoryTest extends TownRepositoryContract {

    private static final Instant NOW = Instant.parse("2026-11-24T08:00:00Z");

    @Autowired
    private MongoTownRepository repository;

    @Autowired
    private StoredDocuments documents;

    @Override
    protected TownRepository repository() {
        return repository;
    }

    @Test
    void insertTowns_storesTheKeysOfAllNames() {
        repository.insertTowns(
                List.of(TownFixture.create().withOtherNames("Maegenwil").build()));

        documents
                .assertThat(TownDocument.COLLECTION, TownFixture.ID)
                .hasField("keys", List.of("magenwil", "maegenwil"))
                .hasField("region", "CH-AG");
    }

    @Test
    void updateFile_failed_storesTheReasonAndNoCount() {
        TownFile loading = repository.insertFile(TownFile.loading("CH", NOW));

        repository.updateFile(loading.failed(NOW, "download.geonames.org answered 503"));

        documents
                .assertThat(TownFileDocument.COLLECTION, "CH")
                .hasField("state", "failed")
                .hasField("reason", "download.geonames.org answered 503")
                .hasNoFields("count", "until");
    }
}
