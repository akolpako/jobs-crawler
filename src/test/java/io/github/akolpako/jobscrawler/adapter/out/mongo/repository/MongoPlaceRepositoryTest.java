package io.github.akolpako.jobscrawler.adapter.out.mongo.repository;

import io.github.akolpako.jobscrawler.adapter.out.mongo.MongoSliceTest;
import io.github.akolpako.jobscrawler.adapter.out.mongo.PlaceAliasDocument;
import io.github.akolpako.jobscrawler.adapter.out.mongo.PlaceDocument;
import io.github.akolpako.jobscrawler.adapter.out.mongo.StoredDocuments;
import io.github.akolpako.jobscrawler.application.port.out.place.PlaceRepository;
import io.github.akolpako.jobscrawler.application.port.out.place.PlaceRepositoryContract;
import io.github.akolpako.jobscrawler.domain.fixture.PlaceAliasFixture;
import io.github.akolpako.jobscrawler.domain.fixture.PlaceFixture;
import io.github.akolpako.jobscrawler.domain.place.Place;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

@MongoSliceTest
class MongoPlaceRepositoryTest extends PlaceRepositoryContract {

    @Autowired
    private MongoPlaceRepository repository;

    @Autowired
    private StoredDocuments documents;

    @Override
    protected PlaceRepository repository() {
        return repository;
    }

    @Test
    void insert_region_storesKindByKeyAndNameKey() {
        Place stored = repository.insert(PlaceFixture.region()
                .unsaved()
                .withName("Zürich")
                .withCode("CH-ZH")
                .build());

        documents
                .assertThat(PlaceDocument.COLLECTION, stored.id())
                .hasField("kind", "region")
                .hasField("nameKey", "zurich")
                .hasField("code", "CH-ZH")
                .hasField("by", "agent");
    }

    @Test
    void insert_city_storesNoCode() {
        Place stored = repository.insert(PlaceFixture.city().unsaved().build());

        documents.assertThat(PlaceDocument.COLLECTION, stored.id()).hasNoFields("code", "possibleDuplicateOf");
    }

    @Test
    void insertAlias_resolved_storesStateAndPlacesFlat() {
        repository.insertAlias(
                PlaceAliasFixture.create().unsaved().resolved("p1").build());

        documents
                .assertThat(PlaceAliasDocument.COLLECTION, "zug")
                .hasField("state", "resolved")
                .hasField("placeIds", List.of("p1"))
                .hasField("raw", "Zug");
    }

    @Test
    void insertAlias_noPlace_storesTheStateWithoutPlaces() {
        repository.insertAlias(PlaceAliasFixture.create().unsaved().noPlace().build());

        documents
                .assertThat(PlaceAliasDocument.COLLECTION, "zug")
                .hasField("state", "no_place")
                .hasField("by", "user")
                .hasNoFields("placeIds");
    }

    @Test
    void insertAlias_pending_storesNoPlaces() {
        repository.insertAlias(PlaceAliasFixture.create().unsaved().build());

        documents
                .assertThat(PlaceAliasDocument.COLLECTION, "zug")
                .hasField("state", "pending")
                .hasNoFields("placeIds");
    }
}
