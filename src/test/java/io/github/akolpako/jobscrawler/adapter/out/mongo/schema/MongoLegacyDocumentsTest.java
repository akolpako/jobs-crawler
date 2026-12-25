package io.github.akolpako.jobscrawler.adapter.out.mongo.schema;

import java.util.Map;
import org.junit.jupiter.params.provider.CsvSource;
import java.util.Date;
import org.bson.types.Decimal128;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.data.mongodb.core.query.Criteria.where;
import static org.springframework.data.mongodb.core.query.Query.query;

import ch.qos.logback.classic.Level;
import ch.qos.logback.classic.Logger;
import io.github.akolpako.jobscrawler.adapter.out.mongo.ApplicationDocument;
import io.github.akolpako.jobscrawler.adapter.out.mongo.CompanyDocument;
import io.github.akolpako.jobscrawler.adapter.out.mongo.ModelKeyDocument;
import io.github.akolpako.jobscrawler.adapter.out.mongo.MongoSliceTest;
import io.github.akolpako.jobscrawler.adapter.out.mongo.SliceClock;
import io.github.akolpako.jobscrawler.adapter.out.mongo.SourceConfigDocument;
import io.github.akolpako.jobscrawler.adapter.out.mongo.StoredDocuments;
import io.github.akolpako.jobscrawler.adapter.out.mongo.TownFileDocument;
import io.github.akolpako.jobscrawler.adapter.out.mongo.VacancyDocument;
import io.github.akolpako.jobscrawler.adapter.out.mongo.repository.MongoApplicationRepository;
import io.github.akolpako.jobscrawler.adapter.out.mongo.repository.MongoCompanyRepository;
import io.github.akolpako.jobscrawler.adapter.out.mongo.repository.MongoModelKeyRepository;
import io.github.akolpako.jobscrawler.adapter.out.mongo.repository.MongoModelSettingsRepository;
import io.github.akolpako.jobscrawler.adapter.out.mongo.repository.MongoPlaceRepository;
import io.github.akolpako.jobscrawler.adapter.out.mongo.repository.MongoVacancyRepository;
import io.github.akolpako.jobscrawler.adapter.out.mongo.repository.Versioned;
import io.github.akolpako.jobscrawler.adapter.out.mongo.secret.MasterKeyFile;
import io.github.akolpako.jobscrawler.adapter.out.mongo.secret.SecretCipher;
import io.github.akolpako.jobscrawler.adapter.out.mongo.secret.SecretProperties;
import io.github.akolpako.jobscrawler.domain.assertion.VacancyAssert;
import io.github.akolpako.jobscrawler.domain.company.Company;
import io.github.akolpako.jobscrawler.domain.config.TitleRules;
import io.github.akolpako.jobscrawler.domain.evaluation.FilterResult;
import io.github.akolpako.jobscrawler.domain.evaluation.Rating;
import io.github.akolpako.jobscrawler.domain.fixture.AiSettingsFixture;
import io.github.akolpako.jobscrawler.domain.fixture.ApplicationFixture;
import io.github.akolpako.jobscrawler.domain.fixture.FilterResultFixture;
import io.github.akolpako.jobscrawler.domain.fixture.ModelKeyFixture;
import io.github.akolpako.jobscrawler.domain.fixture.OfferedModelFixture;
import io.github.akolpako.jobscrawler.domain.fixture.PlaceAliasFixture;
import io.github.akolpako.jobscrawler.domain.fixture.PlaceFixture;
import io.github.akolpako.jobscrawler.domain.fixture.VacancyCardFixture;
import io.github.akolpako.jobscrawler.domain.fixture.VacancyFixture;
import io.github.akolpako.jobscrawler.domain.model.KeyCheckOutcome;
import io.github.akolpako.jobscrawler.domain.model.ProviderKind;
import io.github.akolpako.jobscrawler.domain.place.Place;
import io.github.akolpako.jobscrawler.domain.place.TownFile;
import io.github.akolpako.jobscrawler.domain.shared.Actor;
import io.github.akolpako.jobscrawler.domain.tracker.Application;
import io.github.akolpako.jobscrawler.domain.vacancy.Attrs;
import io.github.akolpako.jobscrawler.domain.vacancy.Vacancy;
import io.github.akolpako.jobscrawler.domain.vacancy.VacancyStatus;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.Objects;
import java.util.stream.Stream;
import org.bson.Document;
import org.bson.types.ObjectId;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.data.mongodb.core.MongoOperations;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.query.Query;
import org.springframework.data.mongodb.core.query.Update;

@MongoSliceTest
class MongoLegacyDocumentsTest {

    private static final Instant NOW = Instant.parse("2026-11-14T08:00:00Z");
    private static final Instant MIGRATED_AT = SliceClock.NOW;

    private static final Instant KEY_CHECKED_AT = Instant.parse("2026-12-05T09:01:00Z");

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

    @Autowired
    private MongoModelKeyRepository modelKeys;

    @Autowired
    private MongoModelSettingsRepository modelSettings;

    @TempDir
    private Path secrets;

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

    private void plainKeyBefore11() {
        modelKeys.save(ModelKeyFixture.create()
                .withCheck(KEY_CHECKED_AT, KeyCheckOutcome.ACCEPTED)
                .withOffered(KEY_CHECKED_AT, OfferedModelFixture.create())
                .build());
        mongo.updateFirst(
                query(where("_id").is("anthropic")),
                new Update().set("key", ModelKeyFixture.KEY).unset("sealedKey"),
                ModelKeyDocument.COLLECTION);
    }

    private Document storedKey() {
        return mongo.findById("anthropic", Document.class, ModelKeyDocument.COLLECTION);
    }

    @Test
    void encryptModelKeys_plainKey_isEncryptedAndReadAsBefore() {
        plainKeyBefore11();

        int encrypted = legacy.encryptModelKeys();

        assertThat(encrypted).isEqualTo(1);
        documents
                .assertThat(ModelKeyDocument.COLLECTION, "anthropic")
                .hasNoFields("key")
                .holdsNowhere(ModelKeyFixture.KEY);
        assertThat(modelKeys.find(ProviderKind.ANTHROPIC))
                .contains(ModelKeyFixture.create()
                        .withCheck(KEY_CHECKED_AT, KeyCheckOutcome.ACCEPTED)
                        .withOffered(KEY_CHECKED_AT, OfferedModelFixture.create())
                        .withVersion(1L)
                        .build());
    }

    @Test
    void encryptModelKeys_secondTime_changesNothing() {
        plainKeyBefore11();
        legacy.encryptModelKeys();
        Document afterFirst = storedKey();

        int second = legacy.encryptModelKeys();

        assertThat(second).isZero();
        assertThat(storedKey()).isEqualTo(afterFirst);
    }

    @Test
    void encryptModelKeys_masterKeyCannotBeCreated_stopsAndKeepsThePlainKey() throws IOException {
        plainKeyBefore11();
        Document before = storedKey();
        Path folder = Files.writeString(secrets.resolve("secrets"), "a file where the folder should be");
        MongoLegacyDocuments server = new MongoLegacyDocuments(
                mongo,
                Clock.systemUTC(),
                new SecretCipher(new MasterKeyFile(new SecretProperties(folder.resolve("master.key")))));

        assertThatThrownBy(server::encryptModelKeys)
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining(folder.resolve("master.key").toString())
                .hasMessageNotContaining(ModelKeyFixture.KEY);
        assertThat(storedKey()).isEqualTo(before);
    }

    @Nested
    class CitiesWithoutValue {

        @Autowired
        private MongoPlaceRepository places;

        private String storedWithCity(String externalId, String city, String... placeIds) {
            Vacancy stored = vacancies.insert(Vacancy.discover(
                    VacancyCardFixture.create().withExternalId(externalId).build(), RULES, null, NOW));
            mongo.updateFirst(
                    query(where("_id").is(stored.id())),
                    new Update().set("city", city).set("placeKey", "null").set("placeIds", List.of(placeIds)),
                    VacancyDocument.COLLECTION);
            return stored.id();
        }

        private Place storedRegionNamedNull() {
            Place country = places.insert(PlaceFixture.country().unsaved().build());
            return places.insert(PlaceFixture.region()
                    .unsaved()
                    .withName("null")
                    .withParentId(country.id())
                    .build());
        }

        private Place storedCityNamedNull() {
            return places.insert(PlaceFixture.city()
                    .unsaved()
                    .withName("null")
                    .withParentId(storedRegionNamedNull().id())
                    .build());
        }

        private String idOf(Place place) {
            return Objects.requireNonNull(place.id());
        }

        @ParameterizedTest
        @ValueSource(strings = {"null", "NULL", "undefined"})
        void dropCitiesWithoutValue_cityStoredAsWord_losesCityKeyAndPlaces(String word) {
            String id = storedWithCity("1", word, "place-1");

            legacy.dropCitiesWithoutValue();

            documents.assertThat(VacancyDocument.COLLECTION, id).hasNoFields("city", "placeKey", "placeIds");
            assertThat(vacancies.findById(id)).get(VacancyAssert.VACANCY).hasVersion(1L);
        }

        @Test
        void dropCitiesWithoutValue_realCity_isKept() {
            Vacancy vacancy = vacancies.insert(Vacancy.discover(
                    VacancyCardFixture.create().withCity("Nullford").build(), RULES, null, NOW));

            legacy.dropCitiesWithoutValue();

            assertThat(vacancies.findById(vacancy.id()))
                    .get(VacancyAssert.VACANCY)
                    .hasSameStateAs(vacancy);
        }

        @Test
        void dropCitiesWithoutValue_spellingAndPlacesNothingHolds_areRemoved() {
            Place city = storedCityNamedNull();
            places.insertAlias(PlaceAliasFixture.create()
                    .unsaved()
                    .withRaw("null")
                    .resolved(idOf(city))
                    .build());
            storedWithCity("1", "null", idOf(city));

            legacy.dropCitiesWithoutValue();

            assertThat(places.findAliasesByKeys(List.of("null"))).isEmpty();
            assertThat(places.findAll()).extracting(Place::name).containsExactly("Switzerland");
        }

        @Test
        void dropCitiesWithoutValue_placePointingToARemovedOne_losesThePointer() {
            Place city = storedCityNamedNull();
            Place other = places.insert(PlaceFixture.city()
                    .unsaved()
                    .withParentId(city.parentId())
                    .withPossibleDuplicateOf(city.id())
                    .build());

            legacy.dropCitiesWithoutValue();

            assertThat(places.findById(idOf(other)))
                    .get()
                    .extracting(Place::possibleDuplicateOf)
                    .isNull();
        }

        @Test
        void dropCitiesWithoutValue_placeWithAVacancyOfAnotherCity_isKeptWithThePlaceAboveIt() {
            Place city = storedCityNamedNull();
            String id = storedWithCity("1", "Zug", idOf(city));

            legacy.dropCitiesWithoutValue();

            assertThat(places.findAll()).hasSize(3);
            documents.assertThat(VacancyDocument.COLLECTION, id).hasField("city", "Zug");
        }

        @Test
        void dropCitiesWithoutValue_placeLinkedToASourceLocation_isKept() {
            Place region = storedRegionNamedNull();
            mongo.insert(
                    new Document("_id", "jobsch")
                            .append("locations", List.of(new Document("query", "x").append("placeId", region.id()))),
                    SourceConfigDocument.COLLECTION);

            legacy.dropCitiesWithoutValue();

            assertThat(places.findById(idOf(region))).isPresent();
        }

        @Test
        void dropCitiesWithoutValue_secondTime_changesNothing() {
            storedCityNamedNull();
            storedWithCity("1", "null");
            legacy.dropCitiesWithoutValue();

            assertThat(legacy.dropCitiesWithoutValue()).isZero();
        }
    }

    @Nested
    class OldDefaultCostLimit {

        private void storedWithCostLimit(String costUsd) {
            modelSettings.save(
                    AiSettingsFixture.create().withLimits(100, costUsd).build());
        }

        @Test
        void clearOldDefaultCostLimit_twoDollars_isClearedWithNewVersion() {
            storedWithCostLimit("2.00");

            int changed = legacy.clearOldDefaultCostLimit();

            assertThat(changed).isOne();
            assertThat(modelSettings.find())
                    .contains(AiSettingsFixture.create()
                            .withLimits(100, "0.00")
                            .withVersion(1)
                            .build());
        }

        @Test
        void clearOldDefaultCostLimit_anotherAmount_isKept() {
            storedWithCostLimit("2.50");

            int changed = legacy.clearOldDefaultCostLimit();

            assertThat(changed).isZero();
            assertThat(modelSettings.find())
                    .contains(AiSettingsFixture.create()
                            .withLimits(100, "2.50")
                            .withVersion(0)
                            .build());
        }

        @Test
        void clearOldDefaultCostLimit_runTwice_changesNothingMore() {
            storedWithCostLimit("2.00");
            legacy.clearOldDefaultCostLimit();

            int changed = legacy.clearOldDefaultCostLimit();

            assertThat(changed).isZero();
            assertThat(modelSettings.find())
                    .contains(AiSettingsFixture.create()
                            .withLimits(100, "0.00")
                            .withVersion(1)
                            .build());
        }

        @Test
        void clearOldDefaultCostLimit_nothingStored_changesNothing() {
            assertThat(legacy.clearOldDefaultCostLimit()).isZero();
        }
    }

    @Nested
    class TownsOfRussia {

        private void storedTownFile(String country, String state) {
            mongo.insert(
                    new Document("_id", country)
                            .append("state", state)
                            .append("at", NOW)
                            .append("count", 2500)
                            .append("version", 1L),
                    TownFileDocument.COLLECTION);
        }

        private TownFileDocument townFile(String country) {
            return Objects.requireNonNull(mongo.findById(country, TownFileDocument.class));
        }

        @Test
        void outdateRussianTowns_downloaded_isMarkedWithNewVersion() {
            storedTownFile("RU", "ready");

            int changed = legacy.outdateRussianTowns();

            assertThat(changed).isOne();
            assertThat(townFile("RU").toDomain())
                    .isEqualTo(new TownFile("RU", new TownFile.State.Ready(NOW, 2500, true), 2L));
        }

        @Test
        void outdateRussianTowns_anotherCountry_isKept() {
            storedTownFile("CH", "ready");

            int changed = legacy.outdateRussianTowns();

            assertThat(changed).isZero();
            assertThat(townFile("CH").toDomain())
                    .isEqualTo(new TownFile("CH", new TownFile.State.Ready(NOW, 2500, false), 1L));
        }

        @Test
        void outdateRussianTowns_runTwice_changesNothingMore() {
            storedTownFile("RU", "ready");
            legacy.outdateRussianTowns();

            int changed = legacy.outdateRussianTowns();

            assertThat(changed).isZero();
            assertThat(townFile("RU").version()).isEqualTo(2L);
        }
    }

    @Nested
    @ExtendWith(OutputCaptureExtension.class)
    class TemplateLogsOnDebug {

        private final Logger template = (Logger) LoggerFactory.getLogger(MongoTemplate.class);
        private Level level;

        @BeforeEach
        void logTemplateOnDebug() {
            plainKeyBefore11();
            level = template.getLevel();
            template.setLevel(Level.DEBUG);
        }

        @AfterEach
        void restoreLevel() {
            template.setLevel(level);
        }

        @Test
        void encryptModelKeys_plainKey_logsNoPartOfIt(CapturedOutput output) {
            int before = output.getAll().length();

            legacy.encryptModelKeys();

            assertThat(output.getAll().substring(before)).doesNotContain(ModelKeyFixture.KEY);
        }
    }

    @Nested
    class ModelsPerTask {

        private static final String SETTINGS = "model_settings";
        private static final String KEYS = "model_keys";

        private void storedSettings(String choice) {
            Document settings = Document.parse(choice)
                    .append("_id", "model")
                    .append("provider", "anthropic")
                    .append("limits", limits(20, "1.50"))
                    .append("version", 3L);
            mongo.insert(settings, SETTINGS);
        }

        private void storedKey() {
            mongo.insert(oldKey(), KEYS);
        }

        private static Document oldKey() {
            return new Document("_id", "anthropic")
                    .append("sealedKey", new Document("nonce", "bm9uY2U=").append("data", "c2VhbGVk"))
                    .append("hint", "AbCd")
                    .append("savedAt", Date.from(NOW))
                    .append("version", 4L);
        }

        private static Document limits(int vacancies, String costUsd) {
            return new Document("vacanciesPerStage", vacancies).append("costUsd", Decimal128.parse(costUsd));
        }

        private static Document preset(String tier) {
            return new Document("choice", "preset").append("tier", tier);
        }

        private static Document fixed(String model, String effort) {
            return fixedWithoutEffort(model).append("effort", effort);
        }

        private static Document fixedWithoutEffort(String model) {
            return new Document("choice", "fixed").append("provider", "anthropic").append("model", model);
        }

        private static Document everyTask(Document choice) {
            return tasks(choice, choice);
        }

        private static Document tasks(Document small, Document large) {
            return new Document("card_check", small)
                    .append("hard_rules", small)
                    .append("rejection_check", small)
                    .append("translation", small)
                    .append("rating", large)
                    .append("company_briefs", large)
                    .append("cv_review", large)
                    .append("cv_fit", large);
        }

        private Map<String, List<Document>> everythingStored() {
            return Map.of(SETTINGS, mongo.findAll(Document.class, SETTINGS), KEYS, mongo.findAll(Document.class, KEYS));
        }

        @ParameterizedTest
        @ValueSource(strings = {"economy", "balanced", "quality"})
        void giveTasksTheirModels_tier_isThePresetOfEveryTask(String tier) {
            storedSettings("{'mode': 'auto', 'tier': '%s', 'briefs': true, 'translate': true}".formatted(tier));

            int changed = legacy.giveTasksTheirModels();

            assertThat(changed).isOne();
            documents
                    .assertThat(SETTINGS, "model")
                    .hasField("tasks", everyTask(preset(tier)))
                    .hasField("evaluate", "api")
                    .hasField("prepare", "api")
                    .hasField("limits", limits(20, "1.50"))
                    .hasField("version", 4L)
                    .hasNoFields(
                            "provider", "mode", "tier", "smallModel", "largeModel", "briefs", "translate", "cvAdvice");
        }

        @Test
        void giveTasksTheirModels_twoModels_isTheModelOfEachTaskAtItsDefaultEffort() {
            storedSettings("""
                    {"mode": "manual", "smallModel": "claude-haiku-5-5", "largeModel": "claude-sonnet-5-5",
                     "briefs": true, "translate": true, "cvAdvice": true}""");

            legacy.giveTasksTheirModels();

            documents
                    .assertThat(SETTINGS, "model")
                    .hasField(
                            "tasks",
                            tasks(fixed("claude-haiku-5-5", "medium"), fixed("claude-sonnet-5-5", "high")))
                    .hasField("limits", limits(20, "1.50"))
                    .hasNoFields("mode", "smallModel", "largeModel");
        }

        @ParameterizedTest
        @ValueSource(strings = {"claude-haiku-4-5-20251001", "claude-sonnet-9"})
        void giveTasksTheirModels_modelWithoutKnownLevels_getsNoEffort(String model) {
            storedSettings(
                    "{'mode': 'manual', 'smallModel': '%1$s', 'largeModel': '%1$s', 'briefs': true, 'translate': true}"
                            .formatted(model));

            legacy.giveTasksTheirModels();

            documents.assertThat(SETTINGS, "model").hasField("tasks", everyTask(fixedWithoutEffort(model)));
        }

        @ParameterizedTest
        @CsvSource({
            "briefs,    company_briefs, company_briefs",
            "translate, translation,    translation",
            "cvAdvice,  cv_review,      cv_fit"
        })
        void giveTasksTheirModels_switchedOff_isOffForItsTasks(String option, String first, String second) {
            storedSettings("{'mode': 'auto', 'tier': 'quality', '%s': false}".formatted(option));

            legacy.giveTasksTheirModels();

            documents
                    .assertThat(SETTINGS, "model")
                    .hasField(
                            "tasks",
                            everyTask(preset("quality"))
                                    .append(first, new Document("choice", "off"))
                                    .append(second, new Document("choice", "off")));
        }

        @Test
        void giveTasksTheirModels_keyWithoutSettings_worksByBalancedAsBefore() {
            storedKey();

            legacy.giveTasksTheirModels();

            documents
                    .assertThat(SETTINGS, "model")
                    .hasField("tasks", everyTask(preset("balanced")))
                    .hasField("evaluate", "api")
                    .hasField("prepare", "api")
                    .hasField("limits", limits(100, "0.00"))
                    .hasField("version", 0L);
        }

        @Test
        void giveTasksTheirModels_storedKey_isOnlyMarked() {
            storedKey();

            legacy.giveTasksTheirModels();

            assertThat(mongo.findById("anthropic", Document.class, KEYS))
                    .isEqualTo(oldKey().append("shape", 2).append("version", 5L));
        }

        @Test
        void giveTasksTheirModels_keyAndSettings_keepsTheSettingsOfTheUser() {
            storedSettings("{'mode': 'auto', 'tier': 'economy'}");
            storedKey();

            legacy.giveTasksTheirModels();

            documents.assertThat(SETTINGS, "model").hasField("tasks", everyTask(preset("economy")));
        }

        @Test
        void giveTasksTheirModels_keyOfThisServerWithoutSettings_getsNoPlan() {
            mongo.insert(oldKey().append("shape", 2), KEYS);

            int changed = legacy.giveTasksTheirModels();

            assertThat(changed).isZero();
            assertThat(mongo.findAll(Document.class, SETTINGS)).isEmpty();
        }

        @Test
        void giveTasksTheirModels_nothingStored_writesNothing() {
            int changed = legacy.giveTasksTheirModels();

            assertThat(changed).isZero();
            assertThat(mongo.findAll(Document.class, SETTINGS)).isEmpty();
        }

        @ParameterizedTest
        @ValueSource(
                strings = {
                    "{'mode': 'auto', 'tier': 'balanced', 'briefs': false, 'translate': false, 'cvAdvice': false}",
                    "{'mode': 'manual', 'smallModel': 'claude-haiku-4-5-20251001', 'largeModel': 'claude-opus-5-5'}"
                })
        void giveTasksTheirModels_runTwice_changesNothingMore(String choice) {
            storedSettings(choice);
            storedKey();
            legacy.giveTasksTheirModels();
            Map<String, List<Document>> afterFirst = everythingStored();

            int changed = legacy.giveTasksTheirModels();

            assertThat(changed).isZero();
            assertThat(everythingStored()).isEqualTo(afterFirst);
        }

        @Test
        void giveTasksTheirModels_keyWithoutSettingsRunTwice_changesNothingMore() {
            storedKey();
            legacy.giveTasksTheirModels();
            Map<String, List<Document>> afterFirst = everythingStored();

            int changed = legacy.giveTasksTheirModels();

            assertThat(changed).isZero();
            assertThat(everythingStored()).isEqualTo(afterFirst);
        }

        @ParameterizedTest
        @CsvSource({
            "claude-haiku-5-5,  medium",
            "claude-sonnet-5-6, medium",
            "claude-sonnet-5-5, high",
            "claude-sonnet-5,   high",
            "claude-opus-5-6,   medium",
            "claude-opus-5-5,   medium",
            "claude-opus-5,     high"
        })
        void giveTasksTheirModels_modelWithLevels_getsTheOneItWorkedAtUnasked(String model, String effort) {
            storedSettings(
                    "{'mode': 'manual', 'smallModel': '%1$s', 'largeModel': '%1$s', 'briefs': true, 'translate': true}"
                            .formatted(model));

            legacy.giveTasksTheirModels();

            documents.assertThat(SETTINGS, "model").hasField("tasks", everyTask(fixed(model, effort)));
        }
    }
}
