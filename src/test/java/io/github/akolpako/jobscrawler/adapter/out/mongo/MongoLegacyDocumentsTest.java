package io.github.akolpako.jobscrawler.adapter.out.mongo;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.data.mongodb.core.query.Criteria.where;
import static org.springframework.data.mongodb.core.query.Query.query;

import io.github.akolpako.jobscrawler.EmbeddedMongoConfiguration;
import io.github.akolpako.jobscrawler.domain.assertion.VacancyAssert;
import io.github.akolpako.jobscrawler.domain.company.Company;
import io.github.akolpako.jobscrawler.domain.config.TitleRules;
import io.github.akolpako.jobscrawler.domain.evaluation.FilterResult;
import io.github.akolpako.jobscrawler.domain.evaluation.Rating;
import io.github.akolpako.jobscrawler.domain.fixture.ApplicationFixture;
import io.github.akolpako.jobscrawler.domain.fixture.FilterResultFixture;
import io.github.akolpako.jobscrawler.domain.fixture.VacancyCardFixture;
import io.github.akolpako.jobscrawler.domain.fixture.VacancyFixture;
import io.github.akolpako.jobscrawler.domain.shared.Actor;
import io.github.akolpako.jobscrawler.domain.tracker.Application;
import io.github.akolpako.jobscrawler.domain.vacancy.Attrs;
import io.github.akolpako.jobscrawler.domain.vacancy.Vacancy;
import io.github.akolpako.jobscrawler.domain.vacancy.VacancyStatus;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Objects;
import java.util.stream.Stream;
import org.bson.Document;
import org.bson.types.ObjectId;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.mongodb.test.autoconfigure.DataMongoTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.data.mongodb.core.MongoOperations;
import org.springframework.data.mongodb.core.query.Query;
import org.springframework.data.mongodb.core.query.Update;

@DataMongoTest
@Import({
    EmbeddedMongoConfiguration.class,
    MongoIndexes.class,
    MongoLegacyDocuments.class,
    MongoVacancyRepository.class,
    MongoCompanyRepository.class,
    MongoApplicationRepository.class,
    MongoLegacyDocumentsTest.FixedClock.class,
    StoredDocuments.class
})
class MongoLegacyDocumentsTest {

    private static final Instant NOW = Instant.parse("2026-11-14T08:00:00Z");
    private static final Instant MIGRATED_AT = Instant.parse("2026-11-24T08:00:00Z");

    @TestConfiguration(proxyBeanMethods = false)
    static class FixedClock {

        @Bean
        Clock clock() {
            return Clock.fixed(MIGRATED_AT, ZoneOffset.UTC);
        }
    }

    private static final TitleRules RULES = new TitleRules(List.of("engineer"), List.of(), List.of());

    @Autowired
    private MongoIndexes indexes;

    @Autowired
    private MongoLegacyDocuments legacy;

    @Autowired
    private MongoVacancyRepository vacancies;

    @Autowired
    private MongoCompanyRepository companies;

    @Autowired
    private MongoApplicationRepository applications;

    @Autowired
    private MongoOperations mongo;

    @Autowired
    private StoredDocuments documents;

    @AfterEach
    void rebuildSharedCompanyIndexAsStartupDoes() {
        mongo.remove(new Query(), CompanyDocument.COLLECTION);
        indexes.afterSingletonsInstantiated();
    }

    private Vacancy storedBefore218() {
        Vacancy stored =
                vacancies.insert(Vacancy.discover(VacancyCardFixture.create().build(), RULES, null, NOW));
        mongo.updateFirst(
                query(where("_id").is(stored.id())), new Update().unset("version"), VacancyDocument.COLLECTION);
        return vacancies.findById(stored.id()).orElseThrow();
    }

    private Vacancy storedBeforePlaces(String city) {
        Vacancy stored = vacancies.insert(
                Vacancy.discover(VacancyCardFixture.create().withCity(city).build(), RULES, null, NOW));
        mongo.updateFirst(
                query(where("_id").is(stored.id())),
                new Update().unset("placeKey").unset("placeIds"),
                VacancyDocument.COLLECTION);
        return stored;
    }

    private String storedLegacyWatched() {
        return Objects.requireNonNull(mongo.insert(VacancyDocument.from(
                        VacancyFixture.create()
                                .withVersion(null)
                                .legacyWatched(1)
                                .build(),
                        new ObjectId().toHexString()))
                .toDomain()
                .id());
    }

    private String storedWithFilterBefore10(VacancyFixture fixture, Document filter) {
        String id =
                Objects.requireNonNull(mongo.insert(VacancyDocument.from(fixture.build(), new ObjectId().toHexString()))
                        .toDomain()
                        .id());
        mongo.updateFirst(
                query(where("_id").is(new ObjectId(id))),
                new Update().set("filter", filter),
                VacancyDocument.COLLECTION);
        return id;
    }

    private static Document oldFilter(String verdict, String criterion, @Nullable String quote, String step) {
        Document filter =
                new Document("verdict", verdict).append("criterion", criterion).append("step", step);
        return quote == null ? filter : filter.append("quote", quote);
    }

    static Stream<Arguments> filtersBefore10() {
        return Stream.of(
                Arguments.of(
                        VacancyFixture.create().filteredBy("language", "German C1", 1),
                        oldFilter("reject", "language", "German C1", "filter"),
                        FilterResultFixture.rejected("language", "German C1")),
                Arguments.of(
                        VacancyFixture.create().companyBlocked(),
                        oldFilter("reject", "company_blocked", null, "filter"),
                        FilterResult.COMPANY_BLOCKED),
                Arguments.of(
                        VacancyFixture.create().passedUnconfirmed("level", "Junior", 1),
                        oldFilter("pass", "level", null, "filter"),
                        FilterResultFixture.passedUnconfirmed("level", null)),
                Arguments.of(
                        VacancyFixture.create().filteredBy("role", "Stack: Django", 1),
                        oldFilter("reject", "role", "Stack: Django", "rating"),
                        FilterResultFixture.rejectedAtRating("role", "Stack: Django")));
    }

    @ParameterizedTest
    @MethodSource("filtersBefore10")
    void listFilterRules_filterWithOneCriterion_readsWithTheSameMeaning(
            VacancyFixture fixture, Document filter, FilterResult expected) {
        String id = storedWithFilterBefore10(fixture, filter);

        legacy.listFilterRules();

        assertThat(vacancies.findById(id))
                .get(VacancyAssert.VACANCY)
                .hasVersion(1L)
                .evaluation()
                .hasFilter(expected);
    }

    @Test
    void listFilterRules_rejectWithQuote_storesRulesWithoutTheOldFields() {
        String id = storedWithFilterBefore10(
                VacancyFixture.create().filteredBy("language", "German C1", 1),
                oldFilter("reject", "language", "German C1", "filter"));

        legacy.listFilterRules();

        documents
                .assertThat(VacancyDocument.COLLECTION, id)
                .hasField(
                        "filter",
                        new Document("verdict", "reject")
                                .append("step", "filter")
                                .append(
                                        "rules",
                                        List.of(new Document("criterion", "language").append("quote", "German C1"))))
                .hasNoFields("filter.criterion", "filter.quote", "filter.unconfirmed");
    }

    @Test
    void listFilterRules_vacancyWithoutFilter_isNotChanged() {
        String id = Objects.requireNonNull(mongo.insert(
                        VacancyDocument.from(VacancyFixture.create().fetched().build(), new ObjectId().toHexString()))
                .toDomain()
                .id());

        int changed = legacy.listFilterRules();

        assertThat(changed).isZero();
        assertThat(vacancies.findById(id)).get(VacancyAssert.VACANCY).hasVersion(0L);
    }

    @Test
    void listFilterRules_passWithNullCriterion_isNotChanged() {
        String id = storedWithFilterBefore10(
                VacancyFixture.create().passed(1),
                new Document("verdict", "pass").append("criterion", null).append("step", "filter"));

        int changed = legacy.listFilterRules();

        assertThat(changed).isZero();
        documents.assertThat(VacancyDocument.COLLECTION, id).hasNoFields("filter.rules", "filter.unconfirmed");
    }

    @Test
    void listFilterRules_secondTime_changesNothing() {
        storedWithFilterBefore10(
                VacancyFixture.create().filteredBy("language", "German C1", 1),
                oldFilter("reject", "language", "German C1", "filter"));
        storedWithFilterBefore10(
                VacancyFixture.create().withExternalId("a2").passedUnconfirmed("level", "Junior", 1),
                oldFilter("pass", "level", "Junior", "filter"));
        int first = legacy.listFilterRules();

        int second = legacy.listFilterRules();

        assertThat(List.of(first, second)).containsExactly(2, 0);
    }

    private String applicationBefore61() {
        Application stored = applications.insert(ApplicationFixture.create().build());
        mongo.updateFirst(
                query(where("_id").is(stored.id())),
                new Update().unset(Versioned.FIELD),
                ApplicationDocument.COLLECTION);
        return Objects.requireNonNull(stored.id());
    }

    private void companyBefore218WithoutNameKeyOrVersion(String name) {
        dropUniqueNameKeyIndexThatRefusesSecondSuchCompany();
        mongo.insert(new Document("name", name), CompanyDocument.COLLECTION);
    }

    private void dropUniqueNameKeyIndexThatRefusesSecondSuchCompany() {
        if (mongo.indexOps(CompanyDocument.COLLECTION).getIndexInfo().stream()
                .anyMatch(index -> index.getName().equals(MongoIndexes.COMPANY_NAME_KEY_INDEX))) {
            mongo.indexOps(CompanyDocument.COLLECTION).dropIndex(MongoIndexes.COMPANY_NAME_KEY_INDEX);
        }
    }

    @Test
    void read_documentWithoutVersion_hasNoVersion() {
        assertThat(storedBefore218().version()).isNull();
    }

    @Test
    void addVersions_documentWithoutVersion_getsVersionZero() {
        Vacancy old = storedBefore218();

        legacy.addVersions();

        assertThat(vacancies.findById(old.id())).get(VacancyAssert.VACANCY).hasVersion(0L);
    }

    @Test
    void update_documentWithoutVersionAfterAddVersions_isStored() {
        Vacancy old = storedBefore218();
        legacy.addVersions();
        Vacancy current = vacancies.findById(old.id()).orElseThrow();
        current.attachText("Java.", Attrs.NONE, NOW);

        Vacancy saved = vacancies.update(current);

        assertThat(saved.version()).isEqualTo(1L);
        assertThat(mongo.count(new Query(), VacancyDocument.COLLECTION)).isEqualTo(1);
    }

    @Test
    void addNameKeys_companyWithoutNameKey_getsIt() {
        companyBefore218WithoutNameKeyOrVersion("Example (Schweiz) AG");
        legacy.addVersions();

        legacy.addNameKeys();

        assertThat(companies.findAll())
                .singleElement()
                .extracting(Company::nameKey, Company::version)
                .containsExactly("example schweiz ag", 0L);
    }

    @Test
    void addVersions_documentsWithAndWithoutVersion_countsThoseWithout() {
        storedBefore218();
        vacancies.insert(
                Vacancy.discover(VacancyCardFixture.create().withExternalId("2").build(), RULES, null, NOW));

        assertThat(legacy.addVersions()).isEqualTo(1);
    }

    @Test
    void addPlaceKeys_vacancyStoredBeforePlaces_getsTheKeyOfItsCity() {
        Vacancy old = storedBeforePlaces("8005 Zürich");

        legacy.addPlaceKeys();

        assertThat(mongo.findById(new ObjectId(old.id()), Document.class, VacancyDocument.COLLECTION))
                .containsEntry("placeKey", "zurich");
    }

    @Test
    void addPlaceKeys_secondTime_changesNothing() {
        storedBeforePlaces("Zug");
        legacy.addPlaceKeys();

        assertThat(legacy.addPlaceKeys()).isZero();
    }

    @Test
    void addNameKeys_secondTime_changesNothing() {
        companyBefore218WithoutNameKeyOrVersion("Example AG");
        legacy.addNameKeys();

        assertThat(legacy.addNameKeys()).isZero();
    }

    @Test
    void addNameKeys_twoCompaniesWithOneNameKey_stops() {
        companyBefore218WithoutNameKeyOrVersion("Example AG");
        companyBefore218WithoutNameKeyOrVersion("EXAMPLE A.G.");

        assertThatThrownBy(() -> legacy.addNameKeys())
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("Example AG")
                .hasMessageContaining("EXAMPLE A.G.");
    }

    @Test
    void returnWatchedToRating_newInWatchGroup_isPassedWithItsFilterBySystem() {
        String id = storedLegacyWatched();

        int returned = legacy.returnWatchedToRating();

        assertThat(returned).isEqualTo(1);
        assertThat(vacancies.findById(id))
                .get(VacancyAssert.VACANCY)
                .hasStatus(VacancyStatus.PASSED)
                .hasLastChange(MIGRATED_AT, VacancyStatus.NEW, VacancyStatus.PASSED, Actor.SYSTEM)
                .hasVersion(1L)
                .evaluation()
                .hasNoRating()
                .hasFilter(FilterResult.PASSED)
                .hasCriteriaVersion(1);
    }

    @Test
    void returnWatchedToRating_shortlistedInWatchGroup_keepsItReadable() {
        String id = storedLegacyWatched();
        mongo.updateFirst(
                query(where("_id").is(new ObjectId(id))),
                new Update().set("status", "shortlisted"),
                VacancyDocument.COLLECTION);

        int returned = legacy.returnWatchedToRating();

        assertThat(returned).isZero();
        assertThat(vacancies.findById(id))
                .get(VacancyAssert.VACANCY)
                .hasStatus(VacancyStatus.SHORTLISTED)
                .evaluation()
                .hasRating(new Rating(
                        Rating.LEGACY_WATCH, List.of(), List.of(), "Watch list until 2026-12-31: LeetCode", null));
    }

    @Test
    void addApplicationVersions_applicationWithoutVersion_getsVersionZero() {
        String id = applicationBefore61();

        int updated = legacy.addApplicationVersions();

        assertThat(updated).isEqualTo(1);
        assertThat(applications.findById(id))
                .get()
                .extracting(Application::version)
                .isEqualTo(0L);
    }

    @Test
    void update_applicationWithoutVersionAfterAddApplicationVersions_isStoredOnce() {
        String id = applicationBefore61();
        legacy.addApplicationVersions();
        Application current = applications.findById(id).orElseThrow();

        Application saved = applications.update(current.withChannel("LinkedIn"));

        assertThat(saved.version()).isEqualTo(1L);
        assertThat(mongo.count(new Query(), ApplicationDocument.COLLECTION)).isEqualTo(1);
    }

    @Test
    void addApplicationVersions_secondTime_changesNothing() {
        applicationBefore61();
        legacy.addApplicationVersions();

        assertThat(legacy.addApplicationVersions()).isZero();
    }

    @Test
    void addApplicationVersions_applicationWithVersion_keepsIt() {
        Application stored = applications.insert(ApplicationFixture.create().build());
        Application updated = applications.update(stored.withChannel("LinkedIn"));

        int changed = legacy.addApplicationVersions();

        assertThat(changed).isZero();
        assertThat(applications.findById(updated.id())).contains(updated);
    }
}
