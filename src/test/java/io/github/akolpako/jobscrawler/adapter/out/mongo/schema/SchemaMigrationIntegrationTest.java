package io.github.akolpako.jobscrawler.adapter.out.mongo.schema;

import static io.github.akolpako.jobscrawler.application.fake.StoredVacancies.store;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.data.mongodb.core.query.Criteria.where;
import static org.springframework.data.mongodb.core.query.Query.query;

import io.github.akolpako.jobscrawler.EmbeddedMongoConfiguration;
import io.github.akolpako.jobscrawler.adapter.out.mongo.ApplicationDocument;
import io.github.akolpako.jobscrawler.adapter.out.mongo.CompanyDocument;
import io.github.akolpako.jobscrawler.adapter.out.mongo.ModelKeyDocument;
import io.github.akolpako.jobscrawler.adapter.out.mongo.PlaceAliasDocument;
import io.github.akolpako.jobscrawler.adapter.out.mongo.PlaceDocument;
import io.github.akolpako.jobscrawler.adapter.out.mongo.StoredDocuments;
import io.github.akolpako.jobscrawler.adapter.out.mongo.VacancyDocument;
import io.github.akolpako.jobscrawler.adapter.out.mongo.repository.MongoApplicationRepository;
import io.github.akolpako.jobscrawler.adapter.out.mongo.repository.MongoCompanyRepository;
import io.github.akolpako.jobscrawler.adapter.out.mongo.repository.MongoCriteriaRepository;
import io.github.akolpako.jobscrawler.adapter.out.mongo.repository.MongoProviderAccessRepository;
import io.github.akolpako.jobscrawler.adapter.out.mongo.repository.MongoSettingsRepository;
import io.github.akolpako.jobscrawler.adapter.out.mongo.repository.MongoVacancyRepository;
import io.github.akolpako.jobscrawler.adapter.out.mongo.repository.Versioned;
import io.github.akolpako.jobscrawler.application.port.in.config.MigrateSchemaUseCase;
import io.github.akolpako.jobscrawler.domain.assertion.VacancyAssert;
import io.github.akolpako.jobscrawler.domain.company.Company;
import io.github.akolpako.jobscrawler.domain.evaluation.Rating;
import io.github.akolpako.jobscrawler.domain.fixture.ApplicationFixture;
import io.github.akolpako.jobscrawler.domain.fixture.CriteriaFixture;
import io.github.akolpako.jobscrawler.domain.fixture.ModelKeyFixture;
import io.github.akolpako.jobscrawler.domain.fixture.SettingsFixture;
import io.github.akolpako.jobscrawler.domain.fixture.VacancyFixture;
import io.github.akolpako.jobscrawler.domain.model.ProviderKind;
import io.github.akolpako.jobscrawler.domain.tracker.Application;
import io.github.akolpako.jobscrawler.domain.vacancy.Vacancy;
import io.github.akolpako.jobscrawler.domain.vacancy.VacancyStatus;
import java.time.Instant;
import java.util.Date;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import org.bson.Document;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.data.mongodb.core.MongoOperations;
import org.springframework.data.mongodb.core.query.Update;

@SpringBootTest
@Import({EmbeddedMongoConfiguration.class, StoredDocuments.class})
class SchemaMigrationIntegrationTest {

    private static final Instant CRITERIA_SAVED_AT = Instant.parse("2026-11-14T08:00:00Z");
    private static final Rating RATING_BEFORE_SCORES = new Rating("A", List.of(1), List.of(), "Lead.", null);

    @Autowired
    private MigrateSchemaUseCase migrate;

    @Autowired
    private MongoVacancyRepository vacancies;

    @Autowired
    private MongoCompanyRepository companies;

    @Autowired
    private MongoCriteriaRepository criteria;

    @Autowired
    private MongoSettingsRepository settings;

    @Autowired
    private StoredDocuments documents;

    @Autowired
    private MongoOperations mongo;

    @Autowired
    private MongoApplicationRepository applications;

    @Autowired
    private MongoProviderAccessRepository modelKeys;

    private String legacyVacancyId;

    @BeforeEach
    void storeDocumentsOfServerBeforeSchemaSteps() {
        settings.save(SettingsFixture.create().build());
        criteria.insert(CriteriaFixture.create().firstVersion(CRITERIA_SAVED_AT));
        mongo.insert(new Document("name", "Example AG"), CompanyDocument.COLLECTION);
        Vacancy vacancy = store(
                vacancies,
                VacancyFixture.create().withCompany(null, "Example AG").ratedAs(RATING_BEFORE_SCORES, 1));
        mongo.updateFirst(
                query(where("_id").is(vacancy.id())),
                new Update()
                        .unset(Versioned.FIELD)
                        .unset(VacancyDocument.PLACE_KEY)
                        .unset(VacancyDocument.PLACE_IDS),
                VacancyDocument.COLLECTION);
        legacyVacancyId = vacancy.id();
    }

    private Map<String, List<Document>> everyDocument() {
        Map<String, List<Document>> all = new TreeMap<>();
        mongo.getCollectionNames().forEach(name -> all.put(name, mongo.findAll(Document.class, name)));
        return all;
    }

    @Test
    void migrate_databaseWithoutNumber_reachesCurrent() {
        int version = migrate.migrate();

        assertThat(version).isEqualTo(17);
        documents.assertThat(MongoSchemaStore.COLLECTION, MongoSchemaStore.ID).hasField("schemaVersion", 17);
    }

    @Test
    void migrate_databaseWithoutNumber_bringsOldDocumentsUpToDate() {
        migrate.migrate();

        Company company = companies.findAll().getFirst();
        Vacancy vacancy = vacancies.findById(legacyVacancyId).orElseThrow();
        assertThat(company.nameKey()).isEqualTo("example ag");
        VacancyAssert.assertThat(vacancy).hasVersion(2L);
        assertThat(vacancy.companyId()).isEqualTo(company.id());
        assertThat(vacancy.unscored()).isFalse();
    }

    @Test
    void migrate_databaseWithoutNumber_givesTheCityItsKeyAndSpelling() {
        migrate.migrate();

        documents.assertThat(VacancyDocument.COLLECTION, legacyVacancyId).hasField("placeKey", "bern");
        documents.assertThat(PlaceAliasDocument.COLLECTION, "bern").hasField("state", "pending");
    }

    @Test
    void migrate_databaseWithoutNumber_sendsWatchGroupBackToRating() {
        String watched =
                store(vacancies, VacancyFixture.create().legacyWatched(1)).id();

        migrate.migrate();

        assertThat(vacancies.findById(watched))
                .get(VacancyAssert.VACANCY)
                .hasStatus(VacancyStatus.PASSED)
                .evaluation()
                .hasNoRating();
    }

    @Test
    void migrate_databaseAtSchema8_givesApplicationsVersionAndLeavesVersionedOnes() {
        Application versioned = applications.update(
                applications.insert(ApplicationFixture.create().build()).withChannel("LinkedIn"));
        String legacy = applicationWithoutVersion();
        mongo.insert(
                new Document("_id", MongoSchemaStore.ID).append(MongoSchemaStore.FIELD, 8),
                MongoSchemaStore.COLLECTION);

        migrate.migrate();

        documents.assertThat(ApplicationDocument.COLLECTION, legacy).hasField(Versioned.FIELD, 0L);
        assertThat(applications.findById(versioned.id())).contains(versioned);
    }

    private String applicationWithoutVersion() {
        Application stored = applications.insert(
                ApplicationFixture.create().withVacancyId("vacancy-2").build());
        mongo.updateFirst(
                query(where("_id").is(stored.id())),
                new Update().unset(Versioned.FIELD),
                ApplicationDocument.COLLECTION);
        return stored.id();
    }

    @Test
    void migrate_databaseAtSchema10_encryptsTheModelKey() {
        mongo.insert(
                new Document("_id", "anthropic")
                        .append("key", ModelKeyFixture.KEY)
                        .append("hint", "AbCd")
                        .append("savedAt", Date.from(ModelKeyFixture.SAVED_AT))
                        .append("version", 0L),
                ModelKeyDocument.COLLECTION);
        mongo.insert(
                new Document("_id", MongoSchemaStore.ID).append(MongoSchemaStore.FIELD, 10),
                MongoSchemaStore.COLLECTION);

        migrate.migrate();

        assertThat(modelKeys.find(ProviderKind.ANTHROPIC))
                .contains(ModelKeyFixture.create().withVersion(2L).build());
    }

    @Test
    void migrate_databaseAtSchema11_dropsTheCityStoredAsWordNull() {
        mongo.updateFirst(
                query(where("_id").is(legacyVacancyId)),
                new Update().set("city", "null").set(VacancyDocument.PLACE_KEY, "null"),
                VacancyDocument.COLLECTION);
        mongo.insert(
                new Document("_id", MongoSchemaStore.ID).append(MongoSchemaStore.FIELD, 11),
                MongoSchemaStore.COLLECTION);

        migrate.migrate();

        documents.assertThat(VacancyDocument.COLLECTION, legacyVacancyId).hasNoFields("city", "placeKey");
    }

    @Test
    void migrate_databaseAtSchema13_returnsTheCountryOnACityToWaiting() {
        mongo.insert(
                new Document("_id", "place-ch")
                        .append("kind", "country")
                        .append("name", "Switzerland")
                        .append("nameKey", "switzerland")
                        .append("code", "CH")
                        .append("by", "agent")
                        .append("createdAt", Date.from(CRITERIA_SAVED_AT))
                        .append("version", 0L),
                PlaceDocument.COLLECTION);
        mongo.insert(
                new Document("_id", "bern")
                        .append("raw", "Bern")
                        .append("state", "resolved")
                        .append("placeIds", List.of("place-ch"))
                        .append("by", "agent")
                        .append("at", Date.from(CRITERIA_SAVED_AT))
                        .append("version", 0L),
                PlaceAliasDocument.COLLECTION);
        mongo.updateFirst(
                query(where("_id").is(legacyVacancyId)),
                new Update().set(VacancyDocument.PLACE_KEY, "bern").set(VacancyDocument.PLACE_IDS, List.of("place-ch")),
                VacancyDocument.COLLECTION);
        mongo.insert(
                new Document("_id", MongoSchemaStore.ID).append(MongoSchemaStore.FIELD, 13),
                MongoSchemaStore.COLLECTION);

        migrate.migrate();

        documents
                .assertThat(PlaceAliasDocument.COLLECTION, "bern")
                .hasField("state", "pending")
                .hasField("by", "system");
        assertThat(vacancies.findById(legacyVacancyId))
                .get(VacancyAssert.VACANCY)
                .hasPlaces();
    }

    @Test
    void migrate_secondStart_writesNothing() {
        migrate.migrate();
        Map<String, List<Document>> afterFirst = everyDocument();

        migrate.migrate();

        assertThat(everyDocument()).isEqualTo(afterFirst);
    }

    @Test
    void migrate_databaseNewerThanServer_stops() {
        mongo.insert(
                new Document("_id", MongoSchemaStore.ID).append(MongoSchemaStore.FIELD, 18),
                MongoSchemaStore.COLLECTION);

        assertThatThrownBy(migrate::migrate)
                .isInstanceOf(IllegalStateException.class)
                .hasMessage("The database is at schema 18, newer than this server's 17; update the server");
    }
}
