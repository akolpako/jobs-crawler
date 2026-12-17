package io.github.akolpako.jobscrawler.adapter.out.mongo.repository;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import io.github.akolpako.jobscrawler.adapter.out.mongo.MongoSliceTest;
import io.github.akolpako.jobscrawler.adapter.out.mongo.SourceConfigDocument;
import io.github.akolpako.jobscrawler.adapter.out.mongo.StoredDocuments;
import io.github.akolpako.jobscrawler.application.port.out.config.SourceConfigRepository;
import io.github.akolpako.jobscrawler.application.port.out.config.SourceConfigRepositoryContract;
import io.github.akolpako.jobscrawler.application.port.out.shared.ConcurrentUpdateException;
import io.github.akolpako.jobscrawler.domain.config.SourceLimits;
import io.github.akolpako.jobscrawler.domain.config.SourceLocation;
import io.github.akolpako.jobscrawler.domain.fixture.SourceConfigFixture;
import java.util.List;
import org.bson.Document;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.mongodb.core.MongoOperations;

@MongoSliceTest
class MongoSourceConfigRepositoryTest extends SourceConfigRepositoryContract {

    @Autowired
    private MongoSourceConfigRepository repository;

    @Autowired
    private MongoOperations mongo;

    @Autowired
    private StoredDocuments documents;

    @Override
    protected SourceConfigRepository repository() {
        return repository;
    }

    @Test
    void save_changedSinceRead_namesTheSource() {
        repository.save(SourceConfigFixture.create().withId("jobsch").build());

        assertThatThrownBy(() -> repository.save(SourceConfigFixture.create()
                        .withId("jobsch")
                        .withVersion(5L)
                        .build()))
                .isInstanceOf(ConcurrentUpdateException.class)
                .hasMessage("Source config jobsch site changed since it was read, or is gone");
    }

    @Test
    void save_storedAlready_namesTheSource() {
        repository.save(SourceConfigFixture.create().withId("jobsch").build());

        assertThatThrownBy(() -> repository.save(
                        SourceConfigFixture.create().withId("jobsch").build()))
                .isInstanceOf(ConcurrentUpdateException.class)
                .hasMessage("Source config jobsch site is stored already");
    }

    @Test
    void findById_storedBeforeIntervalAndBudget_readsDefaults() {
        mongo.insert(
                new Document("_id", "jobsch")
                        .append("enabled", true)
                        .append("keywords", List.of("java"))
                        .append(
                                "limits",
                                new Document("pagesPerQuery", 30)
                                        .append("textsPerRun", 100)
                                        .append("pauseMs", 1000L)),
                SourceConfigDocument.COLLECTION);

        assertThat(repository.findById("jobsch"))
                .map(config -> config.limits())
                .contains(new SourceLimits(
                        30,
                        100,
                        1000,
                        SourceLimits.DEFAULT_MIN_INTERVAL_MINUTES,
                        SourceLimits.DEFAULT_REQUESTS_PER_DAY));
    }

    @Test
    void findById_storedBeforeCardCheck_readsItOff() {
        mongo.insert(
                new Document("_id", "jobsch")
                        .append("enabled", true)
                        .append("keywords", List.of("java"))
                        .append(
                                "limits",
                                new Document("pagesPerQuery", 30)
                                        .append("textsPerRun", 100)
                                        .append("pauseMs", 1000L)),
                SourceConfigDocument.COLLECTION);

        assertThat(repository.findById("jobsch"))
                .get()
                .extracting(config -> config.cardCheck())
                .isEqualTo(false);
    }

    @Test
    void findById_locationsAsStrings_readsThemNotLinked() {
        mongo.insert(
                new Document("_id", "linkedin")
                        .append("enabled", true)
                        .append("keywords", List.of("java"))
                        .append("locations", List.of("Switzerland", "Bern"))
                        .append(
                                "limits",
                                new Document("pagesPerQuery", 30)
                                        .append("textsPerRun", 100)
                                        .append("pauseMs", 1000L)),
                SourceConfigDocument.COLLECTION);

        assertThat(repository.findById("linkedin"))
                .get()
                .extracting(config -> config.locations())
                .isEqualTo(List.of(SourceLocation.of("Switzerland"), SourceLocation.of("Bern")));
    }

    @Test
    void save_locations_storesUnlinkedAsStringAndLinkedWithPlace() {
        repository.save(SourceConfigFixture.create()
                .withId("linkedin")
                .withLocations(new SourceLocation("Switzerland", "place-ch"), SourceLocation.of("Bern"))
                .build());

        documents
                .assertThat(SourceConfigDocument.COLLECTION, "linkedin")
                .hasField("locations[0]", new Document("query", "Switzerland").append("placeId", "place-ch"))
                .hasField("locations[1]", "Bern");
    }

    @Test
    void findById_locationOfUnknownShape_isRefused() {
        mongo.insert(
                new Document("_id", "linkedin")
                        .append("enabled", true)
                        .append("keywords", List.of("java"))
                        .append("locations", List.of(7))
                        .append(
                                "limits",
                                new Document("pagesPerQuery", 30)
                                        .append("textsPerRun", 100)
                                        .append("pauseMs", 1000L)),
                SourceConfigDocument.COLLECTION);

        assertThatThrownBy(() -> repository.findById("linkedin"))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("neither a string nor {query, placeId}");
    }

    @Test
    void findById_formerQueriesFormat_isRefused() {
        mongo.insert(
                new Document("_id", "jobsch")
                        .append("enabled", true)
                        .append("queries", List.of(new Document("keywords", "java").append("location", null)))
                        .append(
                                "limits",
                                new Document("pagesPerQuery", 30)
                                        .append("textsPerRun", 100)
                                        .append("pauseMs", 1000L)),
                SourceConfigDocument.COLLECTION);

        assertThatThrownBy(() -> repository.findById("jobsch"))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("sources of the former format");
    }
}
