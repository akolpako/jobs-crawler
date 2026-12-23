package io.github.akolpako.jobscrawler.adapter.out.mongo.repository;

import static org.assertj.core.api.Assertions.assertThat;

import io.github.akolpako.jobscrawler.adapter.out.mongo.MongoSliceTest;
import io.github.akolpako.jobscrawler.adapter.out.mongo.RunDocument;
import io.github.akolpako.jobscrawler.adapter.out.mongo.StoredDocuments;
import io.github.akolpako.jobscrawler.adapter.out.mongo.schema.MongoIndexes;
import io.github.akolpako.jobscrawler.application.port.out.run.RunRepository;
import io.github.akolpako.jobscrawler.application.port.out.run.RunRepositoryContract;
import io.github.akolpako.jobscrawler.application.port.out.shared.Paging;
import io.github.akolpako.jobscrawler.domain.assertion.RunAssert;
import io.github.akolpako.jobscrawler.domain.assertion.RunsAssert;
import io.github.akolpako.jobscrawler.domain.fixture.NextAttemptFixture;
import io.github.akolpako.jobscrawler.domain.fixture.RunFixture;
import io.github.akolpako.jobscrawler.domain.fixture.SourceRequestFixture;
import io.github.akolpako.jobscrawler.domain.run.BuiltInCounters;
import io.github.akolpako.jobscrawler.domain.run.CardCheckOutcome;
import io.github.akolpako.jobscrawler.domain.run.ChosenModels;
import io.github.akolpako.jobscrawler.domain.run.RefusedVacancy;
import io.github.akolpako.jobscrawler.domain.run.RequestOutcome;
import io.github.akolpako.jobscrawler.domain.run.Run;
import io.github.akolpako.jobscrawler.domain.run.RunCounters;
import io.github.akolpako.jobscrawler.domain.run.RunMark;
import io.github.akolpako.jobscrawler.domain.run.RunRefusal;
import io.github.akolpako.jobscrawler.domain.run.RunStage;
import io.github.akolpako.jobscrawler.domain.run.RunTrigger;
import io.github.akolpako.jobscrawler.domain.run.SourceRequest;
import java.time.Instant;
import java.util.Date;
import java.util.List;
import java.util.function.UnaryOperator;
import org.bson.Document;
import org.bson.types.ObjectId;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.mongodb.core.MongoOperations;
import org.springframework.data.mongodb.core.index.IndexField;
import org.springframework.data.mongodb.core.index.IndexInfo;
import org.springframework.data.mongodb.core.query.Criteria;
import org.springframework.data.mongodb.core.query.Query;
import org.springframework.data.mongodb.core.query.Update;

@MongoSliceTest
class MongoRunRepositoryTest extends RunRepositoryContract {

    private static final Instant STARTED_AT = Instant.parse("2026-11-14T08:00:00Z");
    private static final Instant FINISHED_AT = Instant.parse("2026-11-14T08:10:00Z");
    private static final String HAIKU = "claude-haiku-5-5";
    private static final String SONNET = "claude-sonnet-5-5";
    private static final String OPUS = "claude-opus-5-5";

    @Autowired
    private MongoRunRepository repository;

    @Autowired
    private MongoOperations mongo;

    @Autowired
    private StoredDocuments documents;

    @Override
    protected RunRepository repository() {
        return repository;
    }

    @Test
    void insert_newRun_storesKeysAsInPlan() {
        Run stored = repository.insert(RunFixture.collect()
                .startedAt(STARTED_AT)
                .withCounters(new RunCounters(40, 12, 3, 9, 7, 25, 2, 4, 0, 0, null))
                .withMarks(RunMark.PAGE_CAP)
                .build());

        documents
                .assertThat(RunDocument.COLLECTION, stored.id())
                .hasField("stage", "collect")
                .hasField("status", "running")
                .hasField("marks", List.of("page_cap"))
                .hasField(
                        "counters",
                        new Document("found", 40)
                                .append("new", 12)
                                .append("titleRejected", 3)
                                .append("saved", 9)
                                .append("fetched", 7)
                                .append("requests", 25)
                                .append("closed", 2)
                                .append("merged", 4));
    }

    @Test
    void insert_collectRunWithCardCheck_storesItsKeys() {
        Run stored = repository.insert(RunFixture.collect()
                .withCardCounters(40, 25, 5, 2)
                .withCardOutcome(CardCheckOutcome.NO_KEY)
                .build());

        documents
                .assertThat(RunDocument.COLLECTION, stored.id())
                .hasField(
                        "cardCheck",
                        new Document("usage", List.of())
                                .append("judged", 40)
                                .append("rejected", 25)
                                .append("deferred", 5)
                                .append("unanswered", 2)
                                .append("outcome", "no_key"));
    }

    @Test
    void findById_collectRunStoredWithoutCardCheck_readsNone() {
        Run stored = repository.insert(RunFixture.collect().withCardCheck().build());
        mongo.updateFirst(
                Query.query(Criteria.where("_id").is(new ObjectId(stored.id()))),
                new Update().unset("cardCheck"),
                RunDocument.COLLECTION);

        assertThat(repository.findById(stored.id())).get(RunAssert.RUN).hasNoCardCheck();
    }

    @Test
    void insert_stepOfBuiltInRun_storesTheRun() {
        Run stored = repository.insert(RunFixture.evaluation(RunStage.FILTER)
                .withBuiltInRunId("built-in-1")
                .build());

        documents.assertThat(RunDocument.COLLECTION, stored.id()).hasField("builtInRunId", "built-in-1");
        assertThat(repository.findById(stored.id())).get(RunAssert.RUN).hasBuiltInRunId("built-in-1");
    }

    @Test
    void findById_builtInStoredBeforeInsteadOfAndNames_readsStoredFallbackAndNoNames() {
        Run run = RunFixture.builtIn()
                .withModelsChosen(new ChosenModels(HAIKU, OPUS, null, SONNET))
                .build();
        run.refused(new RefusedVacancy("vacancy-1", RunStage.FILTER, 2, "no verdict", "Java Engineer", "Example AG"));
        Run stored = repository.insert(run);
        mongo.updateFirst(
                Query.query(Criteria.where("_id").is(new ObjectId(stored.id()))),
                new Update()
                        .unset("builtIn.largeInsteadOf")
                        .unset("builtIn.refused.0.role")
                        .unset("builtIn.refused.0.company"),
                RunDocument.COLLECTION);

        assertThat(repository.findById(stored.id()))
                .get(RunAssert.RUN)
                .hasModelsChosen(new ChosenModels(HAIKU, OPUS, null, null, false, true))
                .hasRefused(new RefusedVacancy("vacancy-1", RunStage.FILTER, 2, "no verdict", null, null));
    }

    @Test
    void findById_smallFallbackStoredWithoutInsteadOf_readsFallback() {
        Run stored = repository.insert(RunFixture.builtIn()
                .withModelsChosen(new ChosenModels(SONNET, OPUS, HAIKU, null))
                .build());
        mongo.updateFirst(
                Query.query(Criteria.where("_id").is(new ObjectId(stored.id()))),
                new Update().unset("builtIn.smallInsteadOf"),
                RunDocument.COLLECTION);

        assertThat(repository.findById(stored.id()))
                .get(RunAssert.RUN)
                .hasModelsChosen(new ChosenModels(SONNET, OPUS, null, null, true, false));
    }

    @Test
    void findById_builtInStoredWithoutFallbackFlags_derivesThemFromInsteadOf() {
        Run stored = repository.insert(RunFixture.builtIn()
                .withModelsChosen(new ChosenModels(HAIKU, OPUS, null, SONNET))
                .build());
        mongo.updateFirst(
                Query.query(Criteria.where("_id").is(new ObjectId(stored.id()))),
                new Update().unset("builtIn.smallFallback").unset("builtIn.largeFallback"),
                RunDocument.COLLECTION);

        assertThat(repository.findById(stored.id()))
                .get(RunAssert.RUN)
                .hasModelsChosen(new ChosenModels(HAIKU, OPUS, null, SONNET, false, true));
    }

    @Test
    void findById_builtInStoredWithoutRatedAfterPassing_readsZero() {
        Run stored = repository.insert(RunFixture.builtIn()
                .withStepCounters(new BuiltInCounters(4, 0, 0, 4, 0, 0, 0, 4, 4))
                .build());
        mongo.updateFirst(
                Query.query(Criteria.where("_id").is(new ObjectId(stored.id()))),
                new Update().unset("builtIn.ratedAfterPassing"),
                RunDocument.COLLECTION);

        assertThat(repository.findById(stored.id()))
                .get(RunAssert.RUN)
                .hasStepCounters(new BuiltInCounters(4, 0, 0, 4, 0, 0, 0, 4, 0));
    }

    @Test
    void insert_fallbackModel_storesWhatItStandsInFor() {
        Run stored = repository.insert(RunFixture.builtIn()
                .withModelsChosen(new ChosenModels(HAIKU, OPUS, null, SONNET))
                .build());

        documents
                .assertThat(RunDocument.COLLECTION, stored.id())
                .hasField("builtIn.largeFallback", true)
                .hasField("builtIn.largeInsteadOf", SONNET);
    }

    @Test
    void insert_stepOfAgent_storesNoRun() {
        Run stored = repository.insert(RunFixture.evaluation(RunStage.FILTER).build());

        documents.assertThat(RunDocument.COLLECTION, stored.id()).hasNoFields("builtInRunId");
    }

    @Test
    void findById_storedBeforeRequestsCounter_readsZeroRequests() {
        ObjectId id = new ObjectId();
        mongo.insert(
                new Document("_id", id)
                        .append("stage", "collect")
                        .append("source", "jobsch")
                        .append("dryRun", false)
                        .append("status", "ok")
                        .append(
                                "counters",
                                new Document("found", 40)
                                        .append("new", 12)
                                        .append("titleRejected", 3)
                                        .append("saved", 9)
                                        .append("fetched", 7))
                        .append("marks", List.of())
                        .append("errors", List.of())
                        .append("startedAt", STARTED_AT)
                        .append("finishedAt", FINISHED_AT),
                RunDocument.COLLECTION);

        assertThat(repository.findById(id.toHexString()))
                .map(Run::counters)
                .contains(new RunCounters(40, 12, 3, 9, 7, 0, 0, 0, 0, 0, null));
    }

    @Test
    void findById_collectStoredBeforeLaunches_readsManualWithoutLaunch() {
        ObjectId id = new ObjectId();
        mongo.insert(
                new Document("_id", id)
                        .append("stage", "collect")
                        .append("source", "jobsch")
                        .append("dryRun", false)
                        .append("status", "ok")
                        .append("counters", new Document())
                        .append("marks", List.of())
                        .append("errors", List.of())
                        .append("startedAt", STARTED_AT)
                        .append("finishedAt", FINISHED_AT),
                RunDocument.COLLECTION);

        assertThat(repository.findById(id.toHexString()))
                .get()
                .extracting(Run::launchId, Run::trigger)
                .containsExactly(null, RunTrigger.MANUAL);
    }

    @Test
    void findById_storedBeforeRetryAfter_readsNone() {
        ObjectId id = new ObjectId();
        mongo.insert(
                new Document("_id", id)
                        .append("stage", "collect")
                        .append("source", "linkedin")
                        .append("dryRun", false)
                        .append("status", "ok")
                        .append("counters", new Document("requests", 1))
                        .append("marks", List.of("blocked"))
                        .append("errors", List.of("LinkedIn search: HTTP 429, blocked"))
                        .append("startedAt", STARTED_AT)
                        .append("finishedAt", FINISHED_AT),
                RunDocument.COLLECTION);

        assertThat(repository.findById(id.toHexString()))
                .get(RunAssert.RUN)
                .hasMarks(RunMark.BLOCKED)
                .hasRetryAfter(null)
                .hasRefusal(null);
    }

    @Test
    void findById_storedBeforeJournal_readsNone() {
        ObjectId id = new ObjectId();
        mongo.insert(
                new Document("_id", id)
                        .append("stage", "collect")
                        .append("source", "linkedin")
                        .append("dryRun", false)
                        .append("status", "ok")
                        .append("counters", new Document("requests", 2))
                        .append("marks", List.of())
                        .append("errors", List.of())
                        .append("startedAt", STARTED_AT)
                        .append("finishedAt", FINISHED_AT),
                RunDocument.COLLECTION);

        assertThat(repository.findById(id.toHexString()))
                .get(RunAssert.RUN)
                .isOk()
                .hasJournal();
    }

    @Test
    void insert_runWithJournal_storesItAsInPlan() {
        Run stored = repository.insert(RunFixture.collect()
                .withJournal(
                        SourceRequestFixture.create().sentAt(STARTED_AT, 900).build())
                .startedAt(STARTED_AT)
                .build());

        documents
                .assertThat(RunDocument.COLLECTION, stored.id())
                .hasField("requests[0].n", 1)
                .hasField("requests[0].endpoint", "search")
                .hasField("requests[0].target", "start=0")
                .hasField("requests[0].attempt", 1)
                .hasField("requests[0].sentAt", Date.from(STARTED_AT))
                .hasField("requests[0].ms", 900L)
                .hasField("requests[0].status", 429)
                .hasField("requests[0].outcome", "throttled")
                .hasField("requests[0].fabric", "prod-lor1")
                .hasField("requests[0].pop", "pop-ezh1")
                .hasField("requests[0].setCookieNames", List.of("ccookie"))
                .hasNoFields("requests[0].retryAfter");
    }

    @Test
    void findById_runWithJournal_readsItBack() {
        SourceRequest refused = SourceRequestFixture.create().build();
        SourceRequest timedOut = SourceRequestFixture.create()
                .withN(2)
                .ofPosting("4000000101")
                .answered(null, RequestOutcome.UNAVAILABLE)
                .withHeaders(null, null, null)
                .withSetCookieNames()
                .build();
        Run stored = repository.insert(
                RunFixture.collect().withJournal(refused, timedOut).build());

        assertThat(repository.findById(stored.id())).get(RunAssert.RUN).hasJournal(refused, timedOut);
    }

    @Test
    void insert_blockedRun_storesRefusalAsInPlan() {
        Run stored = repository.insert(RunFixture.collect()
                .blockedBy(new RunRefusal(3, 21, List.of("Retry-After", "Set-Cookie"), 2))
                .startedAt(STARTED_AT)
                .build());

        documents
                .assertThat(RunDocument.COLLECTION, stored.id())
                .hasField("refusal.request", 3)
                .hasField("refusal.secondsFromStart", 21L)
                .hasField("refusal.headers", List.of("Retry-After", "Set-Cookie"))
                .hasField("refusal.searchPage", 2);
    }

    @Test
    void findById_refusalStoredBeforeSearchPages_readsNone() {
        ObjectId id = new ObjectId();
        mongo.insert(
                new Document("_id", id)
                        .append("stage", "collect")
                        .append("source", "linkedin")
                        .append("dryRun", false)
                        .append("status", "ok")
                        .append("counters", new Document())
                        .append("marks", List.of("blocked"))
                        .append("errors", List.of())
                        .append("startedAt", STARTED_AT)
                        .append("finishedAt", FINISHED_AT)
                        .append("refusal", new Document("request", 2).append("secondsFromStart", 14L)),
                RunDocument.COLLECTION);

        assertThat(repository.findById(id.toHexString()))
                .get(RunAssert.RUN)
                .hasRefusal(new RunRefusal(2, 14, List.of(), null));
    }

    @Test
    void insert_blockedRun_storesRetryAfterAsInPlan() {
        Run stored = repository.insert(RunFixture.collect()
                .blockedWithRetryAfter(FINISHED_AT)
                .startedAt(STARTED_AT)
                .build());

        documents
                .assertThat(RunDocument.COLLECTION, stored.id())
                .hasField("marks", List.of("blocked"))
                .hasField("retryAfter", Date.from(FINISHED_AT));
    }

    @Test
    void insert_collectRunOfLaunch_storesLaunchAndTriggerAsInPlan() {
        Run stored = repository.insert(RunFixture.collect()
                .withTrigger(RunTrigger.AGENT)
                .startedAt(STARTED_AT)
                .build());

        documents
                .assertThat(RunDocument.COLLECTION, stored.id())
                .hasField("launchId", "launch-1")
                .hasField("trigger", "agent");
    }

    @Test
    void findById_evaluationRun_hasNoTrigger() {
        Run stored = repository.insert(
                RunFixture.evaluation(RunStage.RATING).startedAt(STARTED_AT).build());

        assertThat(repository.findById(stored.id()))
                .get()
                .extracting(Run::trigger)
                .isNull();
    }

    @Test
    void insert_evaluationRun_storesOnlyItsCounters() {
        Run stored = repository.insert(RunFixture.evaluation(RunStage.FILTER)
                .startedAt(STARTED_AT)
                .withCounters(RunCounters.evaluation(20, 18, 5))
                .build());

        documents
                .assertThat(RunDocument.COLLECTION, stored.id())
                .hasField("stage", "filter")
                .hasField(
                        "counters",
                        new Document("taken", 20).append("submitted", 18).append("rejected", 5));
    }

    @Test
    void findById_evaluationStoredBeforeRejectedWereCounted_readsThemAsNotCounted() {
        ObjectId id = new ObjectId();
        mongo.insert(
                new Document("_id", id)
                        .append("stage", "filter")
                        .append("dryRun", false)
                        .append("status", "ok")
                        .append("counters", new Document("taken", 37).append("submitted", 37))
                        .append("marks", List.of())
                        .append("errors", List.of())
                        .append("startedAt", STARTED_AT)
                        .append("finishedAt", FINISHED_AT),
                RunDocument.COLLECTION);

        assertThat(repository.findById(id.toHexString()))
                .map(Run::counters)
                .contains(RunCounters.evaluation(37, 37, null));
    }

    @Test
    void indexes_onStart_coverLastAttemptOfSource() {
        List<IndexInfo> indexes = mongo.indexOps(RunDocument.COLLECTION).getIndexInfo();

        assertThat(indexes)
                .filteredOn(index -> index.getName().equals(MongoIndexes.RUN_SOURCE_INDEX))
                .singleElement()
                .extracting(index ->
                        index.getIndexFields().stream().map(IndexField::getKey).toList())
                .isEqualTo(List.of("source", "startedAt"));
    }

    @Test
    void insert_waitingRun_storesTheNextAttemptAsInPlan() {
        Run stored = repository.insert(RunFixture.collect()
                .waitingFor(NextAttemptFixture.create()
                        .ofSearch("java", "Zurich", 2)
                        .at(FINISHED_AT)
                        .build())
                .build());

        documents
                .assertThat(RunDocument.COLLECTION, stored.id())
                .hasField("nextAttempt.reason", "throttled")
                .hasField("nextAttempt.at", Date.from(FINISHED_AT))
                .hasField("nextAttempt.pauseMs", 120_000L)
                .hasField("nextAttempt.endpoint", "search")
                .hasField("nextAttempt.target", "page=2")
                .hasField(
                        "nextAttempt.search",
                        new Document("keywords", "java")
                                .append("location", "Zurich")
                                .append("page", 2))
                .hasField("nextAttempt.attempt", 3);
    }

    @Test
    void update_waitingRunEnded_storesNoNextAttempt() {
        Run run = repository.insert(RunFixture.collect()
                .waitingFor(NextAttemptFixture.create().build())
                .build());
        run.succeed(FINISHED_AT);

        repository.update(run);

        documents.assertThat(RunDocument.COLLECTION, run.id()).hasNoFields("nextAttempt");
    }

    @Test
    void find_waitingRunStoredWithoutThePause_readsItWithoutOne() {
        Run stored = repository.insert(RunFixture.collect()
                .waitingFor(NextAttemptFixture.create().build())
                .build());
        mongo.updateFirst(
                Query.query(Criteria.where("_id").is(stored.id())),
                new Update().unset("nextAttempt.pauseMs"),
                RunDocument.COLLECTION);

        assertThat(repository.findById(stored.id()))
                .get(RunAssert.RUN)
                .isWaitingFor(NextAttemptFixture.create().withoutPause().build());
    }

    @Test
    void insert_searchWithFoundCards_storesThemAsInPlan() {
        Run stored = repository.insert(RunFixture.collect()
                .withJournal(SourceRequestFixture.create()
                        .ofSearch("java", null, 1)
                        .withFound(10)
                        .build())
                .build());

        documents
                .assertThat(RunDocument.COLLECTION, stored.id())
                .hasField("requests[0].search", new Document("keywords", "java").append("page", 1))
                .hasField("requests[0].found", 10);
    }

    @Test
    void find_runningStoredBeforeStops_isNotAskedToStop() {
        ObjectId id = insertWithOldRequests(document -> document.append("status", "running"));

        assertThat(repository.findById(id.toHexString())).get(RunAssert.RUN).isCollecting(false);
        assertThat(repository.isStopRequested(id.toHexString())).isFalse();
    }

    @Test
    void find_runningStoredBeforeNextAttemptAndSearch_readsNeither() {
        ObjectId id = insertWithOldRequests(document -> document.append("status", "running"));

        assertThat(repository.findById(id.toHexString()))
                .get(RunAssert.RUN)
                .isWaitingFor(null)
                .hasJournal(
                        SourceRequestFixture.create()
                                .answered(200, RequestOutcome.OK)
                                .build(),
                        SourceRequestFixture.create().withN(2).build());
    }

    @Test
    void findLaunches_throttledStoredBeforeRefusalStatus_readsItFromTheLastRequest() {
        insertWithOldRequests(document -> document.append("status", "ok")
                .append("finishedAt", FINISHED_AT)
                .append("marks", List.of("throttled"))
                .append("refusal", new Document("request", 2).append("secondsFromStart", 14L)));

        List<Run> launch = repository.findLaunches(new Paging(0, 10)).items().getFirst();

        RunsAssert.assertThat(launch)
                .singleElement()
                .hasJournal(SourceRequestFixture.create().withN(2).build())
                .hasRefusalStatus(429);
    }

    private ObjectId insertWithOldRequests(UnaryOperator<Document> more) {
        ObjectId id = new ObjectId();
        Document run = new Document("_id", id)
                .append("stage", "collect")
                .append("source", "linkedin")
                .append("dryRun", false)
                .append("counters", new Document("requests", 2))
                .append("marks", List.of())
                .append("errors", List.of())
                .append("startedAt", STARTED_AT)
                .append("requests", List.of(oldRequest(1, 200, "ok"), oldRequest(2, 429, "throttled")));
        mongo.insert(more.apply(run), RunDocument.COLLECTION);
        return id;
    }

    private static Document oldRequest(int n, int status, String outcome) {
        return new Document("n", n)
                .append("endpoint", "search")
                .append("target", "start=0")
                .append("attempt", 1)
                .append("sentAt", STARTED_AT)
                .append("ms", 900L)
                .append("status", status)
                .append("outcome", outcome)
                .append("fabric", "prod-lor1")
                .append("pop", "pop-ezh1")
                .append("setCookieNames", List.of("ccookie"));
    }
}
