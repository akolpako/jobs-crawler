package io.github.akolpako.jobscrawler.adapter.out.mongo.schema;

import static org.springframework.data.mongodb.core.query.Criteria.where;
import static org.springframework.data.mongodb.core.query.Query.query;

import com.mongodb.client.MongoCollection;
import com.mongodb.client.model.Filters;
import com.mongodb.client.model.Updates;
import io.github.akolpako.jobscrawler.adapter.out.mongo.ApplicationDocument;
import io.github.akolpako.jobscrawler.adapter.out.mongo.CompanyDocument;
import io.github.akolpako.jobscrawler.adapter.out.mongo.Keys;
import io.github.akolpako.jobscrawler.adapter.out.mongo.ModelKeyDocument;
import io.github.akolpako.jobscrawler.adapter.out.mongo.ModelSettingsDocument;
import io.github.akolpako.jobscrawler.adapter.out.mongo.PlaceAliasDocument;
import io.github.akolpako.jobscrawler.adapter.out.mongo.PlaceDocument;
import io.github.akolpako.jobscrawler.adapter.out.mongo.RunDocument;
import io.github.akolpako.jobscrawler.adapter.out.mongo.SealedKeyDocument;
import io.github.akolpako.jobscrawler.adapter.out.mongo.SettingsDocument;
import io.github.akolpako.jobscrawler.adapter.out.mongo.SourceConfigDocument;
import io.github.akolpako.jobscrawler.adapter.out.mongo.TownFileDocument;
import io.github.akolpako.jobscrawler.adapter.out.mongo.VacancyDocument;
import io.github.akolpako.jobscrawler.adapter.out.mongo.repository.Versioned;
import io.github.akolpako.jobscrawler.adapter.out.mongo.secret.SecretCipher;
import io.github.akolpako.jobscrawler.application.port.out.config.LegacyDocuments;
import io.github.akolpako.jobscrawler.domain.company.CompanyNames;
import io.github.akolpako.jobscrawler.domain.evaluation.FilterResult;
import io.github.akolpako.jobscrawler.domain.evaluation.Rating;
import io.github.akolpako.jobscrawler.domain.place.PlaceKey;
import io.github.akolpako.jobscrawler.domain.shared.Actor;
import io.github.akolpako.jobscrawler.domain.vacancy.VacancyStatus;
import java.math.BigDecimal;
import java.time.Clock;
import java.util.Arrays;
import java.util.Date;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import org.bson.BsonType;
import org.bson.Document;
import org.bson.conversions.Bson;
import org.bson.types.Decimal128;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.mongodb.core.MongoOperations;
import org.springframework.data.mongodb.core.query.Query;
import org.springframework.data.mongodb.core.query.Update;
import org.springframework.data.mongodb.core.schema.JsonSchemaObject;
import org.springframework.stereotype.Component;

/** Works on raw documents: the document classes cannot tell a missing version from a new document. */
@Component
public class MongoLegacyDocuments implements LegacyDocuments {

    /** The collections whose documents carry an optimistic lock version. */
    static final List<String> VERSIONED = List.of(
            VacancyDocument.COLLECTION,
            CompanyDocument.COLLECTION,
            RunDocument.COLLECTION,
            SettingsDocument.COLLECTION,
            SourceConfigDocument.COLLECTION);

    private static final Logger log = LoggerFactory.getLogger(MongoLegacyDocuments.class);

    private static final String NAME_KEY = "nameKey";
    private static final String PLAIN_KEY = "key";
    private static final String CITY = "city";
    private static final String POSSIBLE_DUPLICATE_OF = "possibleDuplicateOf";
    private static final Pattern CITY_WITHOUT_VALUE = Pattern.compile("^(null|undefined)$", Pattern.CASE_INSENSITIVE);
    private static final List<String> KEYS_WITHOUT_VALUE = List.of("null", "undefined");
    private static final String COST_LIMIT = "limits.costUsd";
    private static final Decimal128 OLD_DEFAULT_COST_LIMIT = new Decimal128(new BigDecimal("2.00"));

    private final MongoOperations mongo;
    private final Clock clock;
    private final SecretCipher cipher;

    MongoLegacyDocuments(MongoOperations mongo, Clock clock, SecretCipher cipher) {
        this.mongo = mongo;
        this.clock = clock;
        this.cipher = cipher;
    }

    @Override
    public int addVersions() {
        long updated = 0;
        for (String collection : VERSIONED) {
            updated += mongo.updateMulti(
                            query(where(Versioned.FIELD).exists(false)),
                            new Update().set(Versioned.FIELD, 0L),
                            collection)
                    .getModifiedCount();
        }
        return Math.toIntExact(updated);
    }

    @Override
    public int addApplicationVersions() {
        return Math.toIntExact(mongo.updateMulti(
                        query(where(Versioned.FIELD).exists(false)),
                        new Update().set(Versioned.FIELD, 0L),
                        ApplicationDocument.COLLECTION)
                .getModifiedCount());
    }

    @Override
    public int addNameKeys() {
        List<Document> companies =
                mongo.find(query(where(NAME_KEY).exists(false)), Document.class, CompanyDocument.COLLECTION);
        int updated = 0;
        for (Document company : companies) {
            updated += (int) mongo.updateFirst(
                            query(where("_id")
                                    .is(company.get("_id"))
                                    .and(NAME_KEY)
                                    .exists(false)),
                            new Update().set(NAME_KEY, CompanyNames.key(company.getString("name"))),
                            CompanyDocument.COLLECTION)
                    .getModifiedCount();
        }
        Map<String, List<String>> byKey = mongo.findAll(Document.class, CompanyDocument.COLLECTION).stream()
                .collect(Collectors.groupingBy(
                        company -> String.valueOf(company.get(NAME_KEY)),
                        Collectors.mapping(company -> company.getString("name"), Collectors.toList())));
        List<List<String>> clashes =
                byKey.values().stream().filter(names -> names.size() > 1).toList();
        if (!clashes.isEmpty()) {
            throw new IllegalStateException("Companies with the same name key, merge them before starting: " + clashes);
        }
        return updated;
    }

    /** The key follows from the city, so a whole write of an older copy writes the same: no new version. */
    @Override
    public int addPlaceKeys() {
        Query withoutKey =
                query(where(VacancyDocument.PLACE_KEY).exists(false).and("city").type(JsonSchemaObject.Type.STRING));
        withoutKey.fields().include("city");
        int updated = 0;
        for (Document vacancy : mongo.find(withoutKey, Document.class, VacancyDocument.COLLECTION)) {
            Optional<String> key = PlaceKey.of(vacancy.getString("city"));
            if (key.isPresent()) {
                updated += (int) mongo.updateFirst(
                                query(where("_id")
                                        .is(vacancy.get("_id"))
                                        .and(VacancyDocument.PLACE_KEY)
                                        .exists(false)),
                                new Update().set(VacancyDocument.PLACE_KEY, key.get()),
                                VacancyDocument.COLLECTION)
                        .getModifiedCount();
            }
        }
        return updated;
    }

    /** One update with a pipeline: the rule is built from the fields of each document. */
    @Override
    public int listFilterRules() {
        Document rule = new Document(
                "$cond",
                List.of(
                        new Document(
                                "$eq",
                                Arrays.asList(new Document("$ifNull", Arrays.asList("$filter.quote", null)), null)),
                        new Document("criterion", "$filter.criterion"),
                        new Document("criterion", "$filter.criterion").append("quote", "$filter.quote")));
        Document rules = new Document(
                "$set",
                new Document()
                        .append("filter.rules", onVerdict(Keys.of(FilterResult.Verdict.REJECT), rule))
                        .append("filter.unconfirmed", onVerdict(Keys.of(FilterResult.Verdict.PASS), rule))
                        .append(
                                Versioned.FIELD,
                                new Document(
                                        "$add",
                                        List.of(new Document("$ifNull", List.of("$" + Versioned.FIELD, 0L)), 1L))));
        Document unset = new Document("$unset", List.of("filter.criterion", "filter.quote"));
        return Math.toIntExact(mongo.getCollection(VacancyDocument.COLLECTION)
                .updateMany(new Document("filter.criterion", new Document("$type", "string")), List.of(rules, unset))
                .getModifiedCount());
    }

    private static Document onVerdict(String verdict, Document rule) {
        return new Document(
                "$cond", List.of(new Document("$eq", List.of("$filter.verdict", verdict)), List.of(rule), "$$REMOVE"));
    }

    @Override
    public int returnWatchedToRating() {
        Query watched = query(where("status")
                .is(Keys.of(VacancyStatus.NEW))
                .and("rating.group")
                .is(Rating.LEGACY_WATCH));
        Document change = new Document("at", Date.from(clock.instant()))
                .append("from", Keys.of(VacancyStatus.NEW))
                .append("to", Keys.of(VacancyStatus.PASSED))
                .append("by", Keys.of(Actor.SYSTEM));
        Update back = new Update()
                .set("status", Keys.of(VacancyStatus.PASSED))
                .unset("rating")
                .push("history", change)
                .inc(Versioned.FIELD, 1);
        return Math.toIntExact(
                mongo.updateMulti(watched, back, VacancyDocument.COLLECTION).getModifiedCount());
    }

    /**
     * On the driver's collection: on DEBUG the template logs the body of an update. A document another server wrote
     * between the read and the update is read again.
     */
    @Override
    public int encryptModelKeys() {
        MongoCollection<Document> keys = mongo.getCollection(ModelKeyDocument.COLLECTION);
        Bson plain = Filters.type(PLAIN_KEY, BsonType.STRING);
        int encrypted = 0;
        for (Document stored = keys.find(plain).first();
                stored != null;
                stored = keys.find(plain).first()) {
            encrypted += encrypt(keys, stored);
        }
        return encrypted;
    }

    @Override
    public int dropCitiesWithoutValue() {
        Update noCity = new Update()
                .unset(CITY)
                .unset(VacancyDocument.PLACE_KEY)
                .unset(VacancyDocument.PLACE_IDS)
                .inc(Versioned.FIELD, 1);
        long vacancies = mongo.updateMulti(
                        query(where(CITY).regex(CITY_WITHOUT_VALUE)), noCity, VacancyDocument.COLLECTION)
                .getModifiedCount();
        long spellings = mongo.remove(query(where("_id").in(KEYS_WITHOUT_VALUE)), PlaceAliasDocument.COLLECTION)
                .getDeletedCount();
        return Math.toIntExact(vacancies + spellings) + dropUnheldPlacesWithoutValue();
    }

    @Override
    public int clearOldDefaultCostLimit() {
        Update noLimit = new Update()
                .set(COST_LIMIT, new Decimal128(new BigDecimal("0.00")))
                .inc(Versioned.FIELD, 1);
        return Math.toIntExact(mongo.updateMulti(
                        query(where(COST_LIMIT).is(OLD_DEFAULT_COST_LIMIT)), noLimit, ModelSettingsDocument.COLLECTION)
                .getModifiedCount());
    }

    @Override
    public int outdateRussianTowns() {
        Update outdated = new Update().set("outdated", true).inc(Versioned.FIELD, 1);
        return Math.toIntExact(mongo.updateMulti(
                        query(where("_id")
                                .is("RU")
                                .and("state")
                                .is("ready")
                                .and("outdated")
                                .ne(true)),
                        outdated,
                        TownFileDocument.COLLECTION)
                .getModifiedCount());
    }

    /** A place that goes may be all that held the one above it, so they are looked at again until none goes. */
    private int dropUnheldPlacesWithoutValue() {
        int dropped = 0;
        for (Optional<Document> free = unheldPlaceWithoutValue(); free.isPresent(); free = unheldPlaceWithoutValue()) {
            drop(Objects.requireNonNull(free.get().get("_id"), "a stored place has an id"));
            dropped++;
        }
        placesWithoutValue()
                .forEach(place -> log.warn(
                        "Place {} named \"{}\" is kept: vacancies, spellings, places or sources still use it."
                                + " Rename or merge it",
                        place.get("_id"),
                        place.getString("name")));
        return dropped;
    }

    @Override
    public int giveTasksTheirModels() {
        return new LegacyModelSettings(mongo).giveTasksTheirModels();
    }

    private List<Document> placesWithoutValue() {
        return mongo.find(query(where(NAME_KEY).in(KEYS_WITHOUT_VALUE)), Document.class, PlaceDocument.COLLECTION);
    }

    private Optional<Document> unheldPlaceWithoutValue() {
        return placesWithoutValue().stream()
                .filter(place -> !held(String.valueOf(place.get("_id"))))
                .findFirst();
    }

    private boolean held(String placeId) {
        return mongo.exists(query(where("parentId").is(placeId)), PlaceDocument.COLLECTION)
                || mongo.exists(query(where(VacancyDocument.PLACE_IDS).is(placeId)), VacancyDocument.COLLECTION)
                || mongo.exists(query(where("placeIds").is(placeId)), PlaceAliasDocument.COLLECTION)
                || mongo.exists(query(where("locations.placeId").is(placeId)), SourceConfigDocument.COLLECTION);
    }

    private void drop(Object placeId) {
        mongo.updateMulti(
                query(where(POSSIBLE_DUPLICATE_OF).is(String.valueOf(placeId))),
                new Update().unset(POSSIBLE_DUPLICATE_OF).inc(Versioned.FIELD, 1),
                PlaceDocument.COLLECTION);
        mongo.remove(query(where("_id").is(placeId)), PlaceDocument.COLLECTION);
    }

    private int encrypt(MongoCollection<Document> keys, Document stored) {
        String id = stored.getString("_id");
        SealedKeyDocument sealed = cipher.seal(ModelKeyDocument.COLLECTION, id, stored.getString(PLAIN_KEY));
        Document sealedKey =
                new Document("v", sealed.v()).append("nonce", sealed.nonce()).append("text", sealed.text());
        return (int) keys.updateOne(
                        Filters.and(Filters.eq("_id", id), Filters.eq(Versioned.FIELD, stored.get(Versioned.FIELD))),
                        Updates.combine(
                                Updates.set("sealedKey", sealedKey),
                                Updates.unset(PLAIN_KEY),
                                Updates.inc(Versioned.FIELD, 1L)))
                .getModifiedCount();
    }
}
