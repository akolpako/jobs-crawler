package io.github.akolpako.jobscrawler.adapter.out.mongo.schema;

import static org.assertj.core.api.Assertions.assertThat;

import io.github.akolpako.jobscrawler.adapter.out.mongo.MongoSliceTest;
import io.github.akolpako.jobscrawler.adapter.out.mongo.PlaceDocument;
import io.github.akolpako.jobscrawler.adapter.out.mongo.StoredDocuments;
import io.github.akolpako.jobscrawler.adapter.out.mongo.repository.MongoPlaceRepository;
import io.github.akolpako.jobscrawler.domain.fixture.PlaceFixture;
import io.github.akolpako.jobscrawler.domain.place.Place;
import java.util.function.UnaryOperator;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.domain.Sort.Direction;
import org.springframework.data.mongodb.core.MongoOperations;
import org.springframework.data.mongodb.core.index.Index;
import org.springframework.data.mongodb.core.index.IndexOperations;

@MongoSliceTest
class MongoIndexesTest {

    @Autowired
    private MongoIndexes indexes;

    @Autowired
    private MongoOperations mongo;

    @Autowired
    private MongoPlaceRepository places;

    @Autowired
    private StoredDocuments documents;

    @BeforeEach
    void placeNameIndexAcrossKindsOfAnEarlierVersion() {
        IndexOperations placeIndexes = mongo.indexOps(PlaceDocument.COLLECTION);
        placeIndexes.dropIndex(MongoIndexes.PLACE_NAME_INDEX);
        placeIndexes.createIndex(new Index()
                .on("parentId", Direction.ASC)
                .on("nameKey", Direction.ASC)
                .unique()
                .named(MongoIndexes.PLACE_NAME_ACROSS_KINDS_INDEX));
    }

    @Test
    void create_placeNameIndexAcrossKindsStored_replacesItByOnePerKind() {
        indexes.create(UnaryOperator.identity());

        assertThat(documents.indexNames(PlaceDocument.COLLECTION))
                .contains(MongoIndexes.PLACE_NAME_INDEX)
                .doesNotContain(MongoIndexes.PLACE_NAME_ACROSS_KINDS_INDEX);
    }

    @Test
    void create_twice_keepsTheIndexPerKind() {
        indexes.create(UnaryOperator.identity());

        indexes.create(UnaryOperator.identity());

        assertThat(documents.indexNames(PlaceDocument.COLLECTION))
                .contains(MongoIndexes.PLACE_NAME_INDEX)
                .doesNotContain(MongoIndexes.PLACE_NAME_ACROSS_KINDS_INDEX);
    }

    @Test
    void create_placeNameIndexAcrossKindsStored_takesARegionBesideTheCityOfItsName() {
        Place city = places.insert(PlaceFixture.city()
                .unsaved()
                .withParentId(PlaceFixture.SWITZERLAND)
                .build());
        indexes.create(UnaryOperator.identity());

        Place region = places.insert(PlaceFixture.region().unsaved().build());

        assertThat(places.findAll()).containsExactly(region, city);
    }
}
