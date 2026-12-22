package io.github.akolpako.jobscrawler.adapter.out.mongo.repository;

import static org.springframework.data.mongodb.core.query.Criteria.where;
import static org.springframework.data.mongodb.core.query.Query.query;

import io.github.akolpako.jobscrawler.adapter.out.mongo.Keys;
import io.github.akolpako.jobscrawler.adapter.out.mongo.TraceDocument;
import io.github.akolpako.jobscrawler.adapter.out.mongo.VacancyDocument;
import io.github.akolpako.jobscrawler.application.port.out.shared.StoreRefusal;
import io.github.akolpako.jobscrawler.application.port.out.vacancy.DuplicateVacancyException;
import io.github.akolpako.jobscrawler.application.port.out.vacancy.EvaluatedVacancy;
import io.github.akolpako.jobscrawler.application.port.out.vacancy.OtherMark;
import io.github.akolpako.jobscrawler.application.port.out.vacancy.TitleRejection;
import io.github.akolpako.jobscrawler.application.port.out.vacancy.VacancyRepository;
import io.github.akolpako.jobscrawler.application.port.out.vacancy.VacancyTrace;
import io.github.akolpako.jobscrawler.application.port.out.vacancy.VacancyTraces;
import io.github.akolpako.jobscrawler.application.port.out.vacancy.Waiting;
import io.github.akolpako.jobscrawler.domain.config.StoredTitle;
import io.github.akolpako.jobscrawler.domain.config.TitleOutcome;
import io.github.akolpako.jobscrawler.domain.evaluation.Criteria.HardRule;
import io.github.akolpako.jobscrawler.domain.evaluation.FilterResult;
import io.github.akolpako.jobscrawler.domain.evaluation.Rating;
import io.github.akolpako.jobscrawler.domain.vacancy.ClosedReason;
import io.github.akolpako.jobscrawler.domain.vacancy.DuplicateLink;
import io.github.akolpako.jobscrawler.domain.vacancy.Vacancy;
import io.github.akolpako.jobscrawler.domain.vacancy.VacancyStatus;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.Date;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import org.bson.Document;
import org.bson.types.ObjectId;
import org.jspecify.annotations.Nullable;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.data.domain.Sort;
import org.springframework.data.mongodb.core.MongoOperations;
import org.springframework.data.mongodb.core.aggregation.Aggregation;
import org.springframework.data.mongodb.core.query.Criteria;
import org.springframework.data.mongodb.core.query.Query;
import org.springframework.data.mongodb.core.query.Update;
import org.springframework.data.mongodb.core.schema.JsonSchemaObject;
import org.springframework.stereotype.Repository;

@Repository
public class MongoVacancyRepository implements VacancyRepository, VacancyTraces {

    private static final String LOGO_URL = "logoUrl";

    private static final String OTHER_MARK = io.github.akolpako.jobscrawler.domain.evaluation.Criteria.OTHER;

    /**
     * A text is taken once, so a vacancy's first move to {@code fetched} says when; a later one only sends it back
     * to the evaluation.
     */
    private static final String LAST_TEXT_BY_COMPANY = """
            {$group: {_id: "$companyId", taken: {$max: {$min: {$map: {
                input: {$filter: {input: "$history", cond: {$eq: ["$$this.to", "%s"]}}},
                in: "$$this.at"}}}}}}}
            """.formatted(Keys.of(VacancyStatus.FETCHED));

    private final MongoOperations mongo;

    public MongoVacancyRepository(MongoOperations mongo) {
        this.mongo = mongo;
    }

    @Override
    public Vacancy insert(Vacancy vacancy) {
        if (vacancy.id() != null) {
            throw new IllegalArgumentException("Vacancy " + vacancy.id() + " is already stored");
        }
        if (vacancy.version() != null) {
            throw new IllegalArgumentException("A new vacancy has no version");
        }
        try {
            return mongo.insert(VacancyDocument.from(vacancy, new ObjectId().toHexString()))
                    .toDomain();
        } catch (DuplicateKeyException e) {
            throw duplicate(vacancy, e);
        }
    }

    @Override
    public Vacancy update(Vacancy vacancy) {
        String id = vacancy.id();
        if (id == null) {
            throw new IllegalArgumentException("Vacancy is not stored yet");
        }
        Versioned.require(vacancy.version(), "Vacancy " + id);
        try {
            return Versioned.replace(mongo, VacancyDocument.from(vacancy, id), StoreRefusal.VACANCY_CHANGED.with(id))
                    .toDomain();
        } catch (DuplicateKeyException e) {
            throw duplicate(vacancy, e);
        }
    }

    @Override
    public List<Vacancy> findByCompanyId(String companyId) {
        return find(query(where("companyId").is(companyId)));
    }

    @Override
    public List<Vacancy> findMergedInto(String primaryId) {
        return find(query(where(VacancyDocument.MERGED_INTO).is(primaryId)));
    }

    @Override
    public List<Vacancy> findByIds(Collection<String> ids) {
        return ids.isEmpty() ? List.of() : find(query(where("id").in(ids)));
    }

    @Override
    public List<Vacancy> findLinkedTo(String vacancyId) {
        return find(query(where("duplicateOf.vacancyId").is(vacancyId)));
    }

    @Override
    public List<Vacancy> findDuplicates(DuplicateLink.Kind kind) {
        return find(query(where("duplicateOf.kind").is(Keys.of(kind))));
    }

    private List<Vacancy> find(Query query) {
        return mongo.find(query, VacancyDocument.class).stream()
                .map(VacancyDocument::toDomain)
                .toList();
    }

    @Override
    public Optional<Vacancy> findById(String id) {
        return Optional.ofNullable(mongo.findById(id, VacancyDocument.class)).map(VacancyDocument::toDomain);
    }

    @Override
    public List<Vacancy> findByStatus(VacancyStatus status) {
        return mongo.find(query(where("status").is(Keys.of(status))), VacancyDocument.class).stream()
                .map(VacancyDocument::toDomain)
                .toList();
    }

    @Override
    public long countByStatus(VacancyStatus status) {
        return mongo.count(query(where("status").is(Keys.of(status))), VacancyDocument.class);
    }

    @Override
    public List<TitleRejection> findTitleRejections() {
        Query rejected = query(where("status").is(Keys.of(VacancyStatus.TITLE_REJECTED)));
        rejected.fields().include("role", "titleMatch");
        return mongo.find(rejected, Document.class, VacancyDocument.COLLECTION).stream()
                .map(document -> new TitleRejection(
                        idOf(document), document.getString("role"), document.getString("titleMatch")))
                .toList();
    }

    @Override
    public List<StoredTitle> findTitles() {
        Query titles = query(where("status").ne(Keys.of(VacancyStatus.MERGED)));
        titles.fields().include("role", "rating.group", "filter");
        return mongo.find(titles, Document.class, VacancyDocument.COLLECTION).stream()
                .map(MongoVacancyRepository::storedTitle)
                .toList();
    }

    private static StoredTitle storedTitle(Document document) {
        Document rating = document.get("rating", Document.class);
        Document filter = document.get("filter", Document.class);
        FilterResult result = filter == null
                ? null
                : VacancyDocument.FilterDocument.read(filter).toDomain();
        return new StoredTitle(
                idOf(document),
                document.getString("role"),
                TitleOutcome.of(rating == null ? null : rating.getString("group"), result));
    }

    @Override
    public List<Vacancy> findWaiting(Waiting waiting, int limit) {
        if (limit < 1) {
            throw new IllegalArgumentException("A limit of " + limit + " finds nothing");
        }
        return aggregate(WaitingQueries.freshestFirst(WaitingQueries.waiting(waiting), limit));
    }

    @Override
    public List<Vacancy> findWaitingOfCompanies(Waiting waiting, Collection<String> companyIds) {
        if (companyIds.isEmpty()) {
            return List.of();
        }
        return aggregate(WaitingQueries.freshestFirst(
                WaitingQueries.waiting(waiting).and("companyId").in(companyIds), 0));
    }

    private List<Vacancy> aggregate(Aggregation aggregation) {
        return mongo
                .aggregate(aggregation, VacancyDocument.COLLECTION, VacancyDocument.class)
                .getMappedResults()
                .stream()
                .map(VacancyDocument::toDomain)
                .toList();
    }

    @Override
    public List<Vacancy> findWaitingScreenedWithOther(Waiting waiting) {
        return find(query(WaitingQueries.waiting(waiting).and("criteriaVersion").ne(waiting.criteriaVersion())));
    }

    @Override
    public boolean anyWaitingScreenedWithSame(Waiting waiting) {
        return mongo.exists(
                query(WaitingQueries.waiting(waiting).and("criteriaVersion").is(waiting.criteriaVersion())),
                VacancyDocument.class);
    }

    @Override
    public long countLeased(Waiting waiting) {
        return mongo.count(
                query(where("status")
                        .is(Keys.of(waiting.queue()))
                        .and("lease.queue")
                        .is(Keys.of(waiting.queue()))
                        .and("lease.expiresAt")
                        .gt(waiting.now())
                        .and("lease.criteriaVersion")
                        .is(waiting.criteriaVersion())),
                VacancyDocument.class);
    }

    @Override
    public boolean anyLeaseRanOut(VacancyStatus queue, Instant since, Instant now) {
        return mongo.exists(query(WaitingQueries.ranOut(Keys.of(queue), since, now)), VacancyDocument.class);
    }

    @Override
    public List<EvaluatedVacancy> findEvaluatedBefore(Collection<VacancyStatus> statuses, int version) {
        if (statuses.isEmpty()) {
            return List.of();
        }
        Query evaluated = query(where("status")
                .in(statuses.stream().map(Keys::of).toList())
                .and("criteriaVersion")
                .lt(version));
        evaluated.fields().include("criteriaVersion", "sources.postedAt").slice("history", 1);
        return mongo.find(evaluated, Document.class, VacancyDocument.COLLECTION).stream()
                .map(MongoVacancyRepository::evaluatedVacancy)
                .toList();
    }

    private static EvaluatedVacancy evaluatedVacancy(Document document) {
        LocalDate posted = document.getList("sources", Document.class).stream()
                .map(source -> source.getString("postedAt"))
                .filter(Objects::nonNull)
                .map(LocalDate::parse)
                .min(Comparator.naturalOrder())
                .orElse(null);
        Date discovered = document.getList("history", Document.class).getFirst().getDate("at");
        return new EvaluatedVacancy(
                idOf(document), document.getInteger("criteriaVersion"), posted, discovered.toInstant());
    }

    @Override
    public List<String> findUnscoredIds() {
        Query unscored = query(where("rating")
                .ne(null)
                .and("rating.score")
                .is(null)
                .and("rating.group")
                .ne(Rating.LEGACY_WATCH));
        unscored.fields().include("_id");
        return mongo.find(unscored, Document.class, VacancyDocument.COLLECTION).stream()
                .map(document -> idOf(document))
                .toList();
    }

    @Override
    public List<Vacancy> findWithoutCompany() {
        return mongo.find(query(where("companyId").is(null).and("company").ne(null)), VacancyDocument.class).stream()
                .map(VacancyDocument::toDomain)
                .toList();
    }

    /** Reads only the fields of a trace. */
    @Override
    public List<VacancyTrace> findAllTraces() {
        return traces(TraceDocument.all());
    }

    @Override
    public List<VacancyTrace> findTraces(Set<VacancyStatus> statuses) {
        Query some = TraceDocument.all();
        some.addCriteria(where("status").in(statuses.stream().map(Keys::of).toList()));
        return traces(some);
    }

    private List<VacancyTrace> traces(Query all) {
        List<VacancyTrace> traces = new ArrayList<>();
        mongo.getCollection(VacancyDocument.COLLECTION)
                .find(all.getQueryObject())
                .projection(all.getFieldsObject())
                .forEach(stored -> traces.add(TraceDocument.read(stored).toTrace()));
        return List.copyOf(traces);
    }

    @Override
    public Map<VacancyStatus, Integer> countEachStatus() {
        Map<VacancyStatus, Integer> counts = new EnumMap<>(VacancyStatus.class);
        mongo.getCollection(VacancyDocument.COLLECTION)
                .aggregate(List.of(new Document(
                        "$group", new Document("_id", "$status").append("count", new Document("$sum", 1)))))
                .forEach(group -> counts.put(
                        Keys.parse(
                                VacancyStatus.class,
                                Objects.requireNonNull(group.getString("_id"), "vacancy without status")),
                        Objects.requireNonNull(group.getInteger("count"), "status group without count")));
        return counts;
    }

    @Override
    public Map<List<String>, Integer> countFilteredByRules() {
        Map<List<String>, Integer> counts = new HashMap<>();
        mongo.getCollection(VacancyDocument.COLLECTION)
                .aggregate(List.of(
                        new Document(
                                "$match",
                                new Document("status", Keys.of(VacancyStatus.FILTERED))
                                        .append("filter.step", new Document("$ne", Keys.of(FilterResult.Step.CARD)))),
                        new Document(
                                "$group",
                                new Document("_id", "$filter.rules.criterion")
                                        .append("count", new Document("$sum", 1)))))
                .forEach(group -> counts.merge(
                        ruleKeys(group.getList("_id", String.class)),
                        Objects.requireNonNull(group.getInteger("count"), "rule group without count"),
                        Integer::sum));
        return counts;
    }

    @Override
    public int countFilteredByCard() {
        Query filtered = query(where("status")
                .is(Keys.of(VacancyStatus.FILTERED))
                .and("filter.step")
                .is(Keys.of(FilterResult.Step.CARD)));
        return Math.toIntExact(mongo.count(filtered, VacancyDocument.class));
    }

    private static List<String> ruleKeys(@Nullable List<String> stored) {
        return stored == null ? List.of() : List.copyOf(stored);
    }

    @Override
    public Set<String> findStoredIds(Collection<String> ids) {
        if (ids.isEmpty()) {
            return Set.of();
        }
        Query stored = query(where("_id").in(ids));
        stored.fields().include("_id");
        return mongo.find(stored, Document.class, VacancyDocument.COLLECTION).stream()
                .map(document -> TraceDocument.id(Objects.requireNonNull(document.get("_id"), "vacancy without _id")))
                .collect(Collectors.toUnmodifiableSet());
    }

    @Override
    public List<Vacancy> findRejectedSince(Instant since) {
        return find(query(where("status")
                .is(Keys.of(VacancyStatus.REJECTED))
                .and("history")
                .elemMatch(where("to")
                        .is(Keys.of(VacancyStatus.REJECTED))
                        .and("at")
                        .gt(since))));
    }

    @Override
    public Map<String, Integer> countRejectionsSince(Instant since) {
        Query rejected = query(where("status")
                .is(Keys.of(VacancyStatus.REJECTED))
                .and("rejectReason")
                .ne(null)
                .and("history")
                .elemMatch(where("to")
                        .is(Keys.of(VacancyStatus.REJECTED))
                        .and("at")
                        .gt(since)));
        rejected.fields().include("rejectReason");
        return mongo.find(rejected, Document.class, VacancyDocument.COLLECTION).stream()
                .collect(Collectors.groupingBy(
                        document -> document.getString("rejectReason"), Collectors.summingInt(document -> 1)));
    }

    @Override
    public List<OtherMark> findOtherMarksSince(Instant since) {
        Query marked = query(where("evaluatedAt")
                .gt(since)
                .and("marks")
                .elemMatch(where("key").is(OTHER_MARK).and("text").ne(null)));
        marked.fields().include("marks", "evaluatedAt");
        return mongo.find(marked, Document.class, VacancyDocument.COLLECTION).stream()
                .map(document -> new OtherMark(
                        document.getList("marks", Document.class).stream()
                                .filter(mark -> OTHER_MARK.equals(mark.getString("key")))
                                .map(mark -> mark.getString("text"))
                                .filter(Objects::nonNull)
                                .findFirst()
                                .orElseThrow(),
                        document.getDate("evaluatedAt").toInstant()))
                .toList();
    }

    @Override
    public List<Vacancy> findByLeaseBatchId(String batchId) {
        return mongo.find(query(where("lease.batchId").is(batchId)), VacancyDocument.class).stream()
                .map(VacancyDocument::toDomain)
                .toList();
    }

    @Override
    public Set<String> findKnownExternalIds(String source, Collection<String> externalIds) {
        if (externalIds.isEmpty()) {
            return Set.of();
        }
        Query query = query(where("sources")
                .elemMatch(Criteria.where("source").is(source).and("externalId").in(externalIds)));
        query.fields().include("sources");
        Set<String> wanted = Set.copyOf(externalIds);
        return mongo.find(query, VacancyDocument.class).stream()
                .flatMap(document -> document.sources().stream())
                .filter(ref -> ref.source().equals(source) && wanted.contains(ref.externalId()))
                .map(VacancyDocument.SourceRefDocument::externalId)
                .collect(Collectors.toUnmodifiableSet());
    }

    @Override
    public List<Vacancy> findClosedUnseen(String source, Collection<String> externalIds) {
        if (externalIds.isEmpty()) {
            return List.of();
        }
        return find(query(where("status")
                .is(Keys.of(VacancyStatus.CLOSED))
                .and(VacancyDocument.CLOSED_REASON)
                .is(Keys.of(ClosedReason.UNSEEN))
                .and("sources")
                .elemMatch(Criteria.where("source").is(source).and("externalId").in(externalIds))));
    }

    @Override
    public void markSeen(String source, Collection<String> externalIds, Instant seenAt) {
        if (externalIds.isEmpty()) {
            return;
        }
        Query query = query(where("sources")
                .elemMatch(Criteria.where("source").is(source).and("externalId").in(externalIds)));
        Update update = new Update()
                .set("sources.$[ref].lastSeenAt", seenAt)
                .unset("sources.$[ref].goneAt")
                .inc(Versioned.FIELD, 1)
                .filterArray(Criteria.where("ref.source")
                        .is(source)
                        .and("ref.externalId")
                        .in(externalIds));
        mongo.updateMulti(query, update, VacancyDocument.class);
    }

    @Override
    public void addLogoLinks(String source, Map<String, String> logoByExternalId) {
        logoByExternalId.forEach((externalId, link) -> {
            Criteria withoutLogo = Criteria.where("source")
                    .is(source)
                    .and("externalId")
                    .is(externalId)
                    .and(LOGO_URL)
                    .is(null);
            mongo.updateFirst(
                    query(where("sources").elemMatch(withoutLogo)),
                    new Update()
                            .set("sources.$[ref]." + LOGO_URL, link)
                            .inc(Versioned.FIELD, 1)
                            .filterArray(Criteria.where("ref.source")
                                    .is(source)
                                    .and("ref.externalId")
                                    .is(externalId)
                                    .and("ref." + LOGO_URL)
                                    .is(null)),
                    VacancyDocument.class);
        });
    }

    @Override
    public void shortenRoles(String source, Map<String, String> roleByExternalId) {
        roleByExternalId.forEach((externalId, role) -> mongo.updateFirst(
                query(where("sources.0.source")
                        .is(source)
                        .and("sources.0.externalId")
                        .is(externalId)
                        .and("role")
                        .regex("^" + Pattern.quote(role) + "\\s+[-\u2013]\\s+\\S")),
                new Update().set("role", role).inc(Versioned.FIELD, 1),
                VacancyDocument.class));
    }

    @Override
    public Map<String, String> findLogoLinks(Collection<String> companyIds) {
        if (companyIds.isEmpty()) {
            return Map.of();
        }
        String logo = "sources." + LOGO_URL;
        Aggregation aggregation = Aggregation.newAggregation(
                Aggregation.match(where("companyId").in(companyIds).and(logo).ne(null)),
                Aggregation.unwind("sources"),
                Aggregation.match(where(logo).ne(null)),
                Aggregation.sort(Sort.by(Sort.Direction.DESC, "sources.lastSeenAt")),
                Aggregation.group("companyId").first(logo).as("logo"));
        return mongo.aggregate(aggregation, VacancyDocument.COLLECTION, Document.class).getMappedResults().stream()
                .collect(Collectors.toMap(
                        group -> String.valueOf(group.get("_id")), group -> String.valueOf(group.get("logo"))));
    }

    @Override
    public List<String> findCompaniesWithText(Collection<String> companyIds) {
        if (companyIds.isEmpty()) {
            return List.of();
        }
        Aggregation aggregation = Aggregation.newAggregation(
                Aggregation.match(where("companyId").in(companyIds).and("text").ne(null)),
                Aggregation.stage(LAST_TEXT_BY_COMPANY),
                Aggregation.sort(Sort.by(Sort.Order.desc("taken"), Sort.Order.asc("_id"))));
        return mongo.aggregate(aggregation, VacancyDocument.COLLECTION, Document.class).getMappedResults().stream()
                .map(group -> String.valueOf(group.get("_id")))
                .toList();
    }

    @Override
    public void locate(String placeKey, List<String> placeIds) {
        setPlaces(where(VacancyDocument.PLACE_KEY).is(placeKey), placeIds);
    }

    @Override
    public void clearPlaces(Collection<String> placeKeys) {
        setPlaces(where(VacancyDocument.PLACE_KEY).in(placeKeys), List.of());
    }

    private void setPlaces(Criteria vacancies, List<String> placeIds) {
        mongo.updateMulti(
                query(vacancies),
                new Update().set(VacancyDocument.PLACE_IDS, placeIds).inc(Versioned.FIELD, 1),
                VacancyDocument.class);
    }

    @Override
    public Map<String, Long> countBySource(VacancyStatus status) {
        return count(Aggregation.newAggregation(
                Aggregation.match(where("status").is(Keys.of(status))),
                Aggregation.unwind("sources"),
                Aggregation.group("_id", "sources.source"),
                Aggregation.group("source").count().as("count")));
    }

    @Override
    public Map<String, Long> countByPlace() {
        return count(Aggregation.newAggregation(
                Aggregation.unwind(VacancyDocument.PLACE_IDS),
                Aggregation.group(VacancyDocument.PLACE_IDS).count().as("count")));
    }

    @Override
    public Map<String, Long> countByPlaceKeys(Collection<String> placeKeys) {
        if (placeKeys.isEmpty()) {
            return Map.of();
        }
        return count(Aggregation.newAggregation(
                Aggregation.match(where(VacancyDocument.PLACE_KEY).in(placeKeys)),
                Aggregation.group(VacancyDocument.PLACE_KEY).count().as("count")));
    }

    @Override
    public Optional<Vacancy> findLatestByPlaceKey(String placeKey) {
        Query latest = query(where(VacancyDocument.PLACE_KEY).is(placeKey)).with(Sort.by(Sort.Direction.DESC, "_id"));
        return Optional.ofNullable(mongo.findOne(latest, VacancyDocument.class)).map(VacancyDocument::toDomain);
    }

    @Override
    public Map<String, Long> countComparedByPlaceKeys(Collection<String> placeKeys) {
        if (placeKeys.isEmpty()) {
            return Map.of();
        }
        return count(Aggregation.newAggregation(
                Aggregation.match(comparedIn(where(VacancyDocument.PLACE_KEY).in(placeKeys))),
                Aggregation.group(VacancyDocument.PLACE_KEY).count().as("count")));
    }

    @Override
    public Optional<Vacancy> findLatestComparedByPlaceKey(String placeKey) {
        Query latest = query(comparedIn(where(VacancyDocument.PLACE_KEY).is(placeKey)))
                .with(Sort.by(Sort.Direction.DESC, "_id"));
        return Optional.ofNullable(mongo.findOne(latest, VacancyDocument.class)).map(VacancyDocument::toDomain);
    }

    /** Vacancies of {@code selected} that are compared for duplicates, as {@link #countComparedByPlaceKeys} says. */
    private static Criteria comparedIn(Criteria selected) {
        return new Criteria()
                .andOperator(
                        selected,
                        where("status").ne(Keys.of(VacancyStatus.TITLE_REJECTED)),
                        new Criteria()
                                .orOperator(
                                        where("status").ne(Keys.of(VacancyStatus.FILTERED)),
                                        where(VacancyDocument.FILTER_RULE).ne(HardRule.COMPANY_BLOCKED)));
    }

    @Override
    public List<String> findCities() {
        return mongo.findDistinct(
                query(where("city").type(JsonSchemaObject.Type.STRING)),
                "city",
                VacancyDocument.COLLECTION,
                String.class);
    }

    private Map<String, Long> count(Aggregation aggregation) {
        return mongo.aggregate(aggregation, VacancyDocument.COLLECTION, Document.class).getMappedResults().stream()
                .collect(Collectors.toMap(
                        group -> String.valueOf(group.get("_id")),
                        group -> ((Number) Objects.requireNonNull(group.get("count"), "count")).longValue()));
    }

    /** The id of a raw document, which Mongo holds as an object id when the id is one written as text. */
    private static String idOf(Document document) {
        return Objects.requireNonNull(document.get("_id"), "a stored vacancy has an id")
                .toString();
    }

    private static DuplicateVacancyException duplicate(Vacancy vacancy, DuplicateKeyException cause) {
        String sources = vacancy.sources().stream()
                .map(ref -> ref.source() + ":" + ref.externalId())
                .collect(Collectors.joining(", "));
        return new DuplicateVacancyException(StoreRefusal.DUPLICATE_VACANCY.with(sources.toString()), cause);
    }
}
