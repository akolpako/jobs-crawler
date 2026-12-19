package io.github.akolpako.jobscrawler.adapter.out.mongo.schema;

import io.github.akolpako.jobscrawler.adapter.out.mongo.ApplicationDocument;
import io.github.akolpako.jobscrawler.adapter.out.mongo.CompanyDocument;
import io.github.akolpako.jobscrawler.adapter.out.mongo.DuplicateDecisionDocument;
import io.github.akolpako.jobscrawler.adapter.out.mongo.ModelAnswerDocument;
import io.github.akolpako.jobscrawler.adapter.out.mongo.ModelCallDocument;
import io.github.akolpako.jobscrawler.adapter.out.mongo.PlaceAliasDocument;
import io.github.akolpako.jobscrawler.adapter.out.mongo.PlaceDocument;
import io.github.akolpako.jobscrawler.adapter.out.mongo.RuleProposalDocument;
import io.github.akolpako.jobscrawler.adapter.out.mongo.RunDocument;
import io.github.akolpako.jobscrawler.adapter.out.mongo.TownDocument;
import io.github.akolpako.jobscrawler.adapter.out.mongo.VacancyDocument;
import io.github.akolpako.jobscrawler.adapter.out.mongo.repository.MongoRequestBudget;
import java.time.Duration;
import java.util.function.Function;
import java.util.function.UnaryOperator;
import org.bson.Document;
import org.springframework.beans.factory.SmartInitializingSingleton;
import org.springframework.data.domain.Sort.Direction;
import org.springframework.data.mongodb.core.MongoOperations;
import org.springframework.data.mongodb.core.index.Index;
import org.springframework.data.mongodb.core.index.IndexOperations;
import org.springframework.data.mongodb.core.index.PartialIndexFilter;
import org.springframework.stereotype.Component;

/**
 * Creates the indexes on every start, once every bean is built and so after the schema steps, which fill what an
 * index needs (the name keys of companies), and before the web server takes requests. Creating an existing index is a
 * no-op, also on several instances at once. The index of open runs comes later, see {@link OpenRunIndex}.
 */
@Component
public class MongoIndexes implements SmartInitializingSingleton {

    static final String VACANCY_SOURCE_INDEX = "source_externalId";
    static final String VACANCY_LEASE_INDEX = "lease_batchId";
    static final String VACANCY_DUPLICATE_INDEX = "duplicateOf_vacancyId";
    public static final String RUN_SOURCE_INDEX = "source_startedAt";
    public static final String COMPANY_NAME_KEY_INDEX = "nameKey";
    /** One place of a kind per name key under a parent: a region and the city of its name may stand side by side. */
    static final String PLACE_NAME_INDEX = "parentId_kind_nameKey";
    /** The index {@link #PLACE_NAME_INDEX} replaces: it refused a region where a city of its name stood. */
    static final String PLACE_NAME_ACROSS_KINDS_INDEX = "parentId_nameKey";

    static final String PLACE_CODE_INDEX = "code";
    /** The towns of a country by the beginning of a key of their names. */
    static final String TOWN_KEYS_INDEX = "country_keys";
    /** One application per vacancy; applications outside the pipeline have no vacancy. */
    static final String APPLICATION_VACANCY_INDEX = "vacancyId";
    /**
     * No two applications share a registration key: one link, or one company, role and day, outside the pipeline.
     * Applications of the pipeline and those stored before the keys have none and stay out.
     */
    static final String APPLICATION_REGISTRATION_INDEX = ApplicationDocument.REGISTRATION_KEYS;

    public static final String BUDGET_EXPIRY_INDEX = "expireAt";
    /** Documents a TTL index removes at their {@code expireAt}: model calls and their answers. */
    public static final String EXPIRY_INDEX = "expireAt";
    /** The calls of a run to a model, in time. */
    public static final String MODEL_CALL_RUN_INDEX = "runId_at";
    /** The entries of the journal of duplicates on one pair, in time. */
    public static final String DECISION_PAIR_INDEX = "pairKey_at";
    /** One waiting proposal per change. */
    static final String PROPOSAL_PENDING_INDEX = "fingerprint_pending";

    private final MongoOperations mongo;

    MongoIndexes(MongoOperations mongo) {
        this.mongo = mongo;
    }

    @Override
    public void afterSingletonsInstantiated() {
        create(UnaryOperator.identity());
        createModelCallIndexes();
    }

    /** Creates the indexes on the collections {@code collection} names instead, such as those an import stages. */
    public void create(UnaryOperator<String> collection) {
        Function<String, IndexOperations> indexOps = name -> mongo.indexOps(collection.apply(name));
        indexOps.apply(VacancyDocument.COLLECTION)
                .createIndex(new Index()
                        .on("sources.source", Direction.ASC)
                        .on("sources.externalId", Direction.ASC)
                        .unique()
                        .named(VACANCY_SOURCE_INDEX));
        indexOps.apply(VacancyDocument.COLLECTION).createIndex(new Index("status", Direction.ASC).named("status"));
        indexOps.apply(VacancyDocument.COLLECTION)
                .createIndex(new Index("lease.batchId", Direction.ASC).sparse().named(VACANCY_LEASE_INDEX));
        indexOps.apply(VacancyDocument.COLLECTION)
                .createIndex(new Index("companyId", Direction.ASC).sparse().named("companyId"));
        indexOps.apply(VacancyDocument.COLLECTION)
                .createIndex(new Index("duplicateOf.vacancyId", Direction.ASC)
                        .sparse()
                        .named(VACANCY_DUPLICATE_INDEX));
        indexOps.apply(VacancyDocument.COLLECTION)
                .createIndex(new Index(VacancyDocument.MERGED_INTO, Direction.ASC)
                        .sparse()
                        .named(VacancyDocument.MERGED_INTO));
        indexOps.apply(RunDocument.COLLECTION).createIndex(new Index("status", Direction.ASC).named("status"));
        indexOps.apply(RunDocument.COLLECTION)
                .createIndex(new Index()
                        .on("source", Direction.ASC)
                        .on("startedAt", Direction.DESC)
                        .named(RUN_SOURCE_INDEX));
        indexOps.apply(CompanyDocument.COLLECTION)
                .createIndex(new Index("nameKey", Direction.ASC).unique().named(COMPANY_NAME_KEY_INDEX));
        indexOps.apply(VacancyDocument.COLLECTION)
                .createIndex(new Index(VacancyDocument.PLACE_KEY, Direction.ASC)
                        .sparse()
                        .named(VacancyDocument.PLACE_KEY));
        indexOps.apply(VacancyDocument.COLLECTION)
                .createIndex(new Index(VacancyDocument.PLACE_IDS, Direction.ASC).named(VacancyDocument.PLACE_IDS));
        indexOps.apply(PlaceDocument.COLLECTION)
                .createIndex(new Index()
                        .on("parentId", Direction.ASC)
                        .on("kind", Direction.ASC)
                        .on("nameKey", Direction.ASC)
                        .unique()
                        .named(PLACE_NAME_INDEX));
        dropIfPresent(indexOps.apply(PlaceDocument.COLLECTION), PLACE_NAME_ACROSS_KINDS_INDEX);
        indexOps.apply(PlaceDocument.COLLECTION)
                .createIndex(new Index("code", Direction.ASC)
                        .unique()
                        .partial(PartialIndexFilter.of(new Document("code", new Document("$type", "string"))))
                        .named(PLACE_CODE_INDEX));
        indexOps.apply(PlaceAliasDocument.COLLECTION)
                .createIndex(new Index("placeIds", Direction.ASC).sparse().named("placeIds"));
        indexOps.apply(TownDocument.COLLECTION)
                .createIndex(new Index()
                        .on("country", Direction.ASC)
                        .on("keys", Direction.ASC)
                        .named(TOWN_KEYS_INDEX));
        indexOps.apply(ApplicationDocument.COLLECTION)
                .createIndex(new Index("companyId", Direction.ASC).named("companyId"));
        indexOps.apply(ApplicationDocument.COLLECTION).createIndex(new Index("link", Direction.ASC).named("link"));
        indexOps.apply(ApplicationDocument.COLLECTION)
                .createIndex(new Index("vacancyId", Direction.ASC)
                        .unique()
                        .partial(PartialIndexFilter.of(new Document("vacancyId", new Document("$type", "string"))))
                        .named(APPLICATION_VACANCY_INDEX));
        indexOps.apply(ApplicationDocument.COLLECTION)
                .createIndex(new Index(ApplicationDocument.REGISTRATION_KEYS, Direction.ASC)
                        .unique()
                        .partial(PartialIndexFilter.of(
                                new Document(ApplicationDocument.REGISTRATION_KEYS, new Document("$exists", true))))
                        .named(APPLICATION_REGISTRATION_INDEX));
        indexOps.apply(DuplicateDecisionDocument.COLLECTION)
                .createIndex(new Index()
                        .on("pairKey", Direction.ASC)
                        .on("at", Direction.ASC)
                        .named(DECISION_PAIR_INDEX));
        indexOps.apply(DuplicateDecisionDocument.COLLECTION)
                .createIndex(new Index("vacancyId", Direction.ASC).named("vacancyId"));
        indexOps.apply(DuplicateDecisionDocument.COLLECTION)
                .createIndex(new Index("otherId", Direction.ASC).named("otherId"));
        indexOps.apply(DuplicateDecisionDocument.COLLECTION).createIndex(new Index("at", Direction.ASC).named("at"));
        indexOps.apply(RuleProposalDocument.COLLECTION)
                .createIndex(new Index(RuleProposalDocument.FINGERPRINT, Direction.ASC)
                        .unique()
                        .partial(PartialIndexFilter.of(new Document(RuleProposalDocument.STATUS, "pending")))
                        .named(PROPOSAL_PENDING_INDEX));
        indexOps.apply(MongoRequestBudget.COLLECTION)
                .createIndex(new Index("expireAt", Direction.ASC)
                        .expire(Duration.ZERO)
                        .named(BUDGET_EXPIRY_INDEX));
    }

    /** Drops an index a newer one replaced, once that one stands, so the data is never without a unique index. */
    private static void dropIfPresent(IndexOperations indexes, String name) {
        if (indexes.getIndexInfo().stream().anyMatch(index -> name.equals(index.getName()))) {
            indexes.dropIndex(name);
        }
    }

    /** The journal of model calls is left out of an archive, so an import never stages it. */
    private void createModelCallIndexes() {
        mongo.indexOps(ModelCallDocument.COLLECTION)
                .createIndex(new Index()
                        .on("runId", Direction.ASC)
                        .on("at", Direction.ASC)
                        .named(MODEL_CALL_RUN_INDEX));
        mongo.indexOps(ModelCallDocument.COLLECTION)
                .createIndex(new Index("expireAt", Direction.ASC)
                        .expire(Duration.ZERO)
                        .named(EXPIRY_INDEX));
        mongo.indexOps(ModelAnswerDocument.COLLECTION)
                .createIndex(new Index("expireAt", Direction.ASC)
                        .expire(Duration.ZERO)
                        .named(EXPIRY_INDEX));
    }
}
