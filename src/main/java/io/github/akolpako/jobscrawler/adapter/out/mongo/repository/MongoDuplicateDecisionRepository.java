package io.github.akolpako.jobscrawler.adapter.out.mongo.repository;

import static org.springframework.data.mongodb.core.query.Criteria.where;
import static org.springframework.data.mongodb.core.query.Query.query;

import io.github.akolpako.jobscrawler.adapter.out.mongo.DuplicateDecisionDocument;
import io.github.akolpako.jobscrawler.adapter.out.mongo.Keys;
import io.github.akolpako.jobscrawler.application.port.out.duplicate.DuplicateDecisionRepository;
import io.github.akolpako.jobscrawler.application.port.out.shared.Paging;
import io.github.akolpako.jobscrawler.application.port.out.shared.ResultPage;
import io.github.akolpako.jobscrawler.domain.duplicate.DuplicateDecision;
import io.github.akolpako.jobscrawler.domain.duplicate.JournalVerdict;
import java.util.ArrayList;
import java.util.Collection;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.bson.Document;
import org.springframework.data.domain.Sort;
import org.springframework.data.mongodb.core.MongoOperations;
import org.springframework.data.mongodb.core.aggregation.Aggregation;
import org.springframework.data.mongodb.core.aggregation.AggregationOperation;
import org.springframework.data.mongodb.core.query.Criteria;
import org.springframework.stereotype.Repository;

@Repository
public class MongoDuplicateDecisionRepository implements DuplicateDecisionRepository {

    private static final Sort OLDEST_FIRST = Sort.by("at", "_id");
    private static final Sort NEWEST_FIRST = Sort.by(Sort.Direction.DESC, "at", "_id");
    private static final Sort LATEST_OF_PAIR_FIRST =
            Sort.by(Sort.Order.asc("pairKey"), Sort.Order.desc("at"), Sort.Order.desc("_id"));

    private final MongoOperations mongo;

    public MongoDuplicateDecisionRepository(MongoOperations mongo) {
        this.mongo = mongo;
    }

    @Override
    public void insert(DuplicateDecision decision) {
        mongo.insert(DuplicateDecisionDocument.from(decision));
    }

    @Override
    public List<DuplicateDecision> findByVacancy(String vacancyId) {
        return mongo
                .find(
                        query(new Criteria()
                                        .orOperator(
                                                where("vacancyId").is(vacancyId),
                                                where("otherId").is(vacancyId)))
                                .with(OLDEST_FIRST),
                        DuplicateDecisionDocument.class)
                .stream()
                .map(DuplicateDecisionDocument::toDomain)
                .toList();
    }

    @Override
    public List<DuplicateDecision> findByPairKeys(Collection<String> pairKeys) {
        if (pairKeys.isEmpty()) {
            return List.of();
        }
        return mongo
                .find(query(where("pairKey").in(pairKeys)).with(OLDEST_FIRST), DuplicateDecisionDocument.class)
                .stream()
                .map(DuplicateDecisionDocument::toDomain)
                .toList();
    }

    @Override
    public ResultPage<DuplicateDecision> findLatestOfPairs(Set<JournalVerdict> verdicts, Paging paging) {
        List<AggregationOperation> latest = new ArrayList<>(List.of(
                Aggregation.sort(LATEST_OF_PAIR_FIRST),
                Aggregation.group("pairKey").first(Aggregation.ROOT).as("entry"),
                Aggregation.replaceRoot("entry")));
        if (!verdicts.isEmpty()) {
            latest.add(Aggregation.match(
                    where("verdict").in(verdicts.stream().map(Keys::of).toList())));
        }
        List<AggregationOperation> page = new ArrayList<>(latest);
        page.add(Aggregation.sort(NEWEST_FIRST));
        page.add(Aggregation.skip(paging.offset()));
        page.add(Aggregation.limit(paging.size()));
        List<DuplicateDecision> items = mongo
                .aggregate(
                        Aggregation.newAggregation(page),
                        DuplicateDecisionDocument.COLLECTION,
                        DuplicateDecisionDocument.class)
                .getMappedResults()
                .stream()
                .map(DuplicateDecisionDocument::toDomain)
                .toList();
        latest.add(Aggregation.count().as("total"));
        Document counted = mongo.aggregate(
                        Aggregation.newAggregation(latest), DuplicateDecisionDocument.COLLECTION, Document.class)
                .getUniqueMappedResult();
        long total = counted == null ? 0 : counted.get("total", Number.class).longValue();
        return new ResultPage<>(items, paging, total);
    }

    @Override
    public Map<JournalVerdict, Long> countLatestOfPairs() {
        Aggregation counting = Aggregation.newAggregation(
                Aggregation.sort(LATEST_OF_PAIR_FIRST),
                Aggregation.group("pairKey").first("verdict").as("verdict"),
                Aggregation.group("verdict").count().as("total"));
        Map<JournalVerdict, Long> counts = new EnumMap<>(JournalVerdict.class);
        mongo.aggregate(counting, DuplicateDecisionDocument.COLLECTION, Document.class)
                .forEach(counted -> counts.put(
                        Keys.parse(JournalVerdict.class, counted.getString("_id")),
                        counted.get("total", Number.class).longValue()));
        return counts;
    }
}
