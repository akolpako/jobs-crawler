package io.github.akolpako.jobscrawler.adapter.out.mongo;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import io.github.akolpako.jobscrawler.EmbeddedMongoConfiguration;
import io.github.akolpako.jobscrawler.application.port.out.tracker.ApplicationRepository;
import io.github.akolpako.jobscrawler.application.port.out.tracker.ApplicationRepositoryContract;
import io.github.akolpako.jobscrawler.domain.fixture.ApplicationFixture;
import io.github.akolpako.jobscrawler.domain.tracker.Application;
import io.github.akolpako.jobscrawler.domain.tracker.ApplicationEvent.Note;
import io.github.akolpako.jobscrawler.domain.tracker.ApplicationEvent.StatusChange;
import io.github.akolpako.jobscrawler.domain.tracker.ApplicationStatus;
import java.time.LocalDate;
import java.util.List;
import org.bson.Document;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.mongodb.test.autoconfigure.DataMongoTest;
import org.springframework.context.annotation.Import;
import org.springframework.data.mongodb.core.MongoOperations;

@DataMongoTest
@Import({EmbeddedMongoConfiguration.class, MongoIndexes.class, MongoApplicationRepository.class, StoredDocuments.class})
class MongoApplicationRepositoryTest extends ApplicationRepositoryContract {

    private static final String LEGACY_ID = "6a1f00000000000000000001";

    @Autowired
    private MongoApplicationRepository repository;

    @Autowired
    private StoredDocuments documents;

    @Autowired
    private MongoOperations mongo;

    @Override
    protected ApplicationRepository repository() {
        return repository;
    }

    private void storeBefore61(String events) {
        mongo.insert(Document.parse("""
                {"_id": {"$oid": "%s"}, "company": "Example Post AG", "role": "Senior Java Engineer",
                 "appliedAt": "2026-10-30", %s}""".formatted(LEGACY_ID, events)), ApplicationDocument.COLLECTION);
    }

    @Test
    void insert_application_storesAppliedAtAsIsoDate() {
        Application stored = repository.insert(ApplicationFixture.create().build());

        documents.assertThat(ApplicationDocument.COLLECTION, stored.id()).hasField("appliedAt", "2026-11-10");
    }

    @Test
    void insert_applicationWithTimeline_storesFlatEventsAndCopyOfStatus() {
        Application stored = repository.insert(ApplicationFixture.create()
                .withChannel("LinkedIn")
                .withEvents(
                        new Note(LocalDate.of(2026, 11, 12), "Coding challenge link received"),
                        new StatusChange(LocalDate.of(2026, 11, 18), ApplicationStatus.INTERVIEW, null))
                .build());

        documents
                .assertThat(ApplicationDocument.COLLECTION, stored.id())
                .hasField("status", "interview")
                .hasField("channel", "LinkedIn")
                .hasField(
                        "events[0]", new Document("at", "2026-11-12").append("note", "Coding challenge link received"))
                .hasField("events[1]", new Document("at", "2026-11-18").append("status", "interview"))
                .hasField("version", 0L)
                .hasNoFields("salary", "notePath");
    }

    @Test
    void insert_applicationOfPipeline_storesNoRegistrationKeys() {
        Application stored = repository.insert(ApplicationFixture.create().build());

        documents
                .assertThat(ApplicationDocument.COLLECTION, stored.id())
                .hasField("status", "applied")
                .hasNoFields("registrationKeys");
    }

    @Test
    void insert_applicationOutsidePipeline_storesItsRegistrationKeys() {
        Application stored = repository.insert(ApplicationFixture.create()
                .withoutVacancyId()
                .withLink("https://www.linkedin.com/jobs/view/4000000102/")
                .build());

        documents
                .assertThat(ApplicationDocument.COLLECTION, stored.id())
                .hasField(
                        "registrationKeys",
                        List.of(
                                "link:https://www.linkedin.com/jobs/view/4000000102",
                                "same:example post ag|senior java engineer|2026-11-10"));
    }

    @Test
    void update_appliedAtOutsidePipeline_storesNewKeys() {
        Application stored =
                repository.insert(ApplicationFixture.create().outsidePipeline().build());

        repository.update(stored.withAppliedAt(LocalDate.of(2026, 11, 9), LocalDate.of(2026, 11, 30)));

        documents
                .assertThat(ApplicationDocument.COLLECTION, stored.id())
                .hasField("registrationKeys", List.of("same:example post ag|senior java engineer|2026-11-09"))
                .hasField("version", 1L);
    }

    @Test
    void findById_documentStoredBefore61_isAppliedWithNothingMore() {
        storeBefore61("\"notePath\": \"/notes/Example.md\"");

        assertThat(repository.findById(LEGACY_ID))
                .contains(ApplicationFixture.create()
                        .withId(LEGACY_ID)
                        .withoutCompanyId()
                        .withoutVacancyId()
                        .withoutLink()
                        .withAppliedAt(LocalDate.of(2026, 10, 30))
                        .withNote("/notes/Example.md")
                        .build());
    }

    @Test
    void findById_documentStoredBefore61_hasStatusApplied() {
        storeBefore61("\"notePath\": \"/notes/Example.md\"");

        assertThat(repository.findById(LEGACY_ID))
                .get()
                .extracting(Application::status)
                .isEqualTo(ApplicationStatus.APPLIED);
    }

    @ParameterizedTest
    @ValueSource(
            strings = {
                "\"events\": [{\"at\": \"2026-11-02\"}]",
                "\"events\": [{\"at\": \"2026-11-02\", \"note\": \" \"}]",
                "\"events\": [{\"at\": \"2026-11-02\", \"status\": \"applied\"}]",
                "\"events\": [{\"at\": \"2026-11-02\", \"status\": \"hired\"}]"
            })
    void findById_brokenEvent_throwsIllegalState(String events) {
        storeBefore61(events);

        assertThatThrownBy(() -> repository.findById(LEGACY_ID))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("An event of application " + LEGACY_ID + " on 2026-11-02");
    }

    @Test
    void findAll_storedCopyOfStatusDisagreesWithEvents_readsStatusFromEvents() {
        storeBefore61("\"status\": \"offer\", \"events\": [{\"at\": \"2026-11-02\", \"status\": \"rejected\"}]");

        assertThat(repository.findAll())
                .singleElement()
                .extracting(Application::status)
                .isEqualTo(ApplicationStatus.REJECTED);
    }
}
