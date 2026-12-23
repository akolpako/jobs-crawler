package io.github.akolpako.jobscrawler.adapter.out.mongo.repository;

import static org.springframework.data.mongodb.core.query.Criteria.where;
import static org.springframework.data.mongodb.core.query.Query.query;

import io.github.akolpako.jobscrawler.adapter.out.mongo.Keys;
import io.github.akolpako.jobscrawler.adapter.out.mongo.RunDocument;
import io.github.akolpako.jobscrawler.application.port.out.run.DuplicateRunException;
import io.github.akolpako.jobscrawler.application.port.out.run.RunRepository;
import io.github.akolpako.jobscrawler.application.port.out.shared.Paging;
import io.github.akolpako.jobscrawler.application.port.out.shared.ResultPage;
import io.github.akolpako.jobscrawler.application.port.out.shared.StoreRefusal;
import io.github.akolpako.jobscrawler.domain.run.Run;
import io.github.akolpako.jobscrawler.domain.run.RunMark;
import io.github.akolpako.jobscrawler.domain.run.RunStage;
import io.github.akolpako.jobscrawler.domain.run.RunStatus;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import org.bson.Document;
import org.bson.types.ObjectId;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.data.domain.Sort;
import org.springframework.data.mongodb.core.MongoOperations;
import org.springframework.data.mongodb.core.query.Criteria;
import org.springframework.data.mongodb.core.query.Query;
import org.springframework.stereotype.Repository;

@Repository
public class MongoRunRepository implements RunRepository {

    private final MongoOperations mongo;

    public MongoRunRepository(MongoOperations mongo) {
        this.mongo = mongo;
    }

    @Override
    public Run insert(Run run) {
        if (run.id() != null) {
            throw new IllegalArgumentException("Run " + run.id() + " is already stored");
        }
        if (run.version() != null) {
            throw new IllegalArgumentException("A new run has no version");
        }
        try {
            return mongo.insert(RunDocument.from(run, new ObjectId().toHexString()))
                    .toDomain();
        } catch (DuplicateKeyException e) {
            String source = run.source();
            throw new DuplicateRunException(
                    source == null
                            ? StoreRefusal.DUPLICATE_RUN.with(run.stage().toString())
                            : StoreRefusal.DUPLICATE_RUN_OF_SOURCE.with(
                                    run.stage().toString(), source),
                    e);
        }
    }

    @Override
    public Run update(Run run) {
        String id = run.id();
        if (id == null) {
            throw new IllegalArgumentException("Run is not stored yet");
        }
        Versioned.require(run.version(), "Run " + id);
        return Versioned.replace(mongo, RunDocument.from(run, id), StoreRefusal.RUN_CHANGED.with(id))
                .toDomain();
    }

    @Override
    public Optional<Run> findById(String id) {
        return Optional.ofNullable(mongo.findById(id, RunDocument.class)).map(RunDocument::toDomain);
    }

    @Override
    public List<Run> findByStatus(RunStatus status) {
        return mongo
                .find(query(where("status").is(Keys.of(status))).with(Sort.by("startedAt")), RunDocument.class)
                .stream()
                .map(RunDocument::toDomain)
                .toList();
    }

    @Override
    public Optional<Run> findLatest(RunStage stage) {
        Query latest = query(where("stage").is(Keys.of(stage)))
                .with(Sort.by(Sort.Order.desc("startedAt"), Sort.Order.desc("_id")))
                .limit(1);
        return Optional.ofNullable(mongo.findOne(latest, RunDocument.class)).map(RunDocument::toDomain);
    }

    @Override
    public Optional<Run> findLatest(RunStage stage, String source) {
        Query latest = query(where("stage").is(Keys.of(stage)).and("source").is(source))
                .with(Sort.by(Sort.Order.desc("startedAt"), Sort.Order.desc("_id")))
                .limit(1);
        return Optional.ofNullable(mongo.findOne(latest, RunDocument.class)).map(RunDocument::toDomain);
    }

    @Override
    public ResultPage<Run> findRecent(Paging paging) {
        long total = mongo.count(new Query(), RunDocument.class);
        Query page = new Query()
                .with(Sort.by(Sort.Order.desc("startedAt"), Sort.Order.desc("_id")))
                .skip(paging.offset())
                .limit(paging.size());
        return new ResultPage<>(listed(page), paging, total);
    }

    @Override
    public Optional<Run> findLastAttempt(String source) {
        Query last = query(where("stage")
                        .is(Keys.of(RunStage.COLLECT))
                        .and("source")
                        .is(source)
                        .and("marks")
                        .ne(Keys.of(RunMark.SKIPPED)))
                .with(Sort.by(Sort.Order.desc("startedAt"), Sort.Order.desc("_id")))
                .limit(1);
        return Optional.ofNullable(mongo.findOne(last, RunDocument.class)).map(RunDocument::toDomain);
    }

    @Override
    public List<Run> findRecentAttempts(String source, int limit) {
        Query recent = query(where("stage")
                        .is(Keys.of(RunStage.COLLECT))
                        .and("source")
                        .is(source)
                        .and("marks")
                        .ne(Keys.of(RunMark.SKIPPED))
                        .orOperator(
                                where("counters.requests").gt(0), where("marks").is(Keys.of(RunMark.BLOCKED))))
                .with(Sort.by(Sort.Order.desc("startedAt"), Sort.Order.desc("_id")))
                .limit(limit);
        return listed(recent);
    }

    @Override
    public List<Run> findRecentSearched(String source, int limit) {
        Query recent = query(searched(source))
                .with(Sort.by(Sort.Order.desc("startedAt"), Sort.Order.desc("_id")))
                .limit(limit);
        return listed(recent);
    }

    @Override
    public List<Instant> findSearchedSince(String source, Instant after) {
        Query since = query(searched(source).and("startedAt").gt(after))
                .with(Sort.by(Sort.Order.asc("startedAt"), Sort.Order.asc("_id")));
        since.fields().include("startedAt");
        return mongo.find(since, Document.class, RunDocument.COLLECTION).stream()
                .map(document -> document.getDate("startedAt").toInstant())
                .toList();
    }

    private static Criteria searched(String source) {
        return where("stage")
                .is(Keys.of(RunStage.COLLECT))
                .and("source")
                .is(source)
                .and("dryRun")
                .is(false)
                .and("status")
                .is(Keys.of(RunStatus.OK))
                .and("marks")
                .nin(
                        Keys.of(RunMark.BLOCKED),
                        Keys.of(RunMark.THROTTLED),
                        Keys.of(RunMark.BUDGET),
                        Keys.of(RunMark.SKIPPED),
                        Keys.of(RunMark.EMPTY),
                        Keys.of(RunMark.STOPPED));
    }

    @Override
    public Optional<Run> findLatestCollected() {
        Query latest = query(where("stage")
                        .is(Keys.of(RunStage.COLLECT))
                        .and("dryRun")
                        .is(false)
                        .and("status")
                        .is(Keys.of(RunStatus.OK))
                        .orOperator(
                                where("marks").nin(Keys.of(RunMark.SKIPPED), Keys.of(RunMark.BLOCKED)),
                                where("marks").is(Keys.of(RunMark.STOPPED))))
                .with(Sort.by(Sort.Order.desc("startedAt"), Sort.Order.desc("_id")))
                .limit(1);
        return Optional.ofNullable(mongo.findOne(latest, RunDocument.class)).map(RunDocument::toDomain);
    }

    @Override
    public Optional<Run> findLatestSubmitted(RunStage stage) {
        Query latest = query(
                        where("stage").is(Keys.of(stage)).and("lastSubmittedAt").ne(null))
                .with(Sort.by(Sort.Order.desc("startedAt"), Sort.Order.desc("_id")))
                .limit(1);
        return Optional.ofNullable(mongo.findOne(latest, RunDocument.class)).map(RunDocument::toDomain);
    }

    @Override
    public List<Run> findStartedSince(RunStage stage, Instant since) {
        Query started = query(where("stage").is(Keys.of(stage)).and("startedAt").gte(since))
                .with(Sort.by(Sort.Order.desc("startedAt"), Sort.Order.desc("_id")));
        return listed(started);
    }

    @Override
    public ResultPage<Run> findRecent(RunStage stage, Paging paging) {
        Query ofStage = query(where("stage").is(Keys.of(stage)));
        long total = mongo.count(ofStage, RunDocument.class);
        ofStage.with(Sort.by(Sort.Order.desc("startedAt"), Sort.Order.desc("_id")))
                .skip(paging.offset())
                .limit(paging.size());
        List<Run> items = listed(ofStage);
        return new ResultPage<>(items, paging, total);
    }

    /**
     * Groups by {@code launchId}, or by {@code _id} for a run stored before launches, in one aggregation that also
     * counts the launches; then reads the runs of the page's launches.
     */
    @Override
    public ResultPage<List<Run>> findLaunches(Paging paging) {
        String collect = Keys.of(RunStage.COLLECT);
        List<Document> pipeline = List.of(
                new Document("$match", new Document("stage", collect)),
                new Document(
                        "$group",
                        new Document("_id", new Document("$ifNull", List.of("$launchId", "$_id")))
                                .append("startedAt", new Document("$min", "$startedAt"))),
                new Document("$sort", new Document("startedAt", -1).append("_id", -1)),
                new Document(
                        "$facet",
                        new Document("total", List.of(new Document("$count", "launches")))
                                .append(
                                        "page",
                                        List.of(
                                                new Document("$skip", paging.offset()),
                                                new Document("$limit", paging.size())))));
        Document result = mongo.execute(
                RunDocument.COLLECTION,
                collection -> collection.aggregate(pipeline).first());
        if (result == null) {
            return new ResultPage<>(List.of(), paging, 0);
        }
        List<Document> totals = result.getList("total", Document.class, List.of());
        long total = totals.isEmpty()
                ? 0
                : totals.getFirst().get("launches", Number.class).longValue();
        List<Object> keys = result.getList("page", Document.class, List.of()).stream()
                .map(launch -> launch.get("_id"))
                .toList();
        if (keys.isEmpty()) {
            return new ResultPage<>(List.of(), paging, total);
        }
        Query runs = query(where("stage")
                .is(collect)
                .orOperator(
                        where("launchId")
                                .in(keys.stream()
                                        .filter(String.class::isInstance)
                                        .toList()),
                        where("_id")
                                .in(keys.stream()
                                        .filter(ObjectId.class::isInstance)
                                        .toList())));
        Map<String, List<Run>> byLaunch = new HashMap<>();
        for (Run run : listed(runs)) {
            String launch = run.launchId();
            String key = launch == null ? Objects.requireNonNull(run.id(), "stored run has no id") : launch;
            byLaunch.computeIfAbsent(key, id -> new ArrayList<>()).add(run);
        }
        Comparator<Run> bySource = Comparator.comparing(run -> Objects.requireNonNullElse(run.source(), ""));
        List<List<Run>> items = keys.stream()
                .map(key -> byLaunch.getOrDefault(key.toString(), List.of()).stream()
                        .sorted(bySource)
                        .toList())
                .filter(launch -> !launch.isEmpty())
                .toList();
        return new ResultPage<>(items, paging, total);
    }

    @Override
    public List<Run> findLaunch(String launchId) {
        Query launch = query(where("stage")
                        .is(Keys.of(RunStage.COLLECT))
                        .orOperator(
                                where("launchId").is(launchId),
                                where("_id").is(launchId).and("launchId").isNull()))
                .with(Sort.by("source"));
        return listed(launch);
    }

    @Override
    public boolean isStopRequested(String id) {
        return mongo.exists(query(where("_id").is(id).and("stopRequested").is(true)), RunDocument.class);
    }

    /** Reads only the last of the {@code requests} of each run: a run may have hundreds. */
    private List<Run> listed(Query query) {
        query.fields().slice("requests", -1);
        return mongo.find(query, RunDocument.class).stream()
                .map(RunDocument::toListed)
                .toList();
    }
}
