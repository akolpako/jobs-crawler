package io.github.akolpako.jobscrawler.adapter.out.mongo.repository;

import static org.springframework.data.mongodb.core.query.Criteria.where;

import io.github.akolpako.jobscrawler.adapter.out.mongo.Keys;
import io.github.akolpako.jobscrawler.application.port.out.vacancy.Waiting;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import org.springframework.data.domain.Sort;
import org.springframework.data.domain.Sort.Direction;
import org.springframework.data.mongodb.core.aggregation.AccumulatorOperators;
import org.springframework.data.mongodb.core.aggregation.Aggregation;
import org.springframework.data.mongodb.core.aggregation.AggregationOperation;
import org.springframework.data.mongodb.core.aggregation.ArrayOperators;
import org.springframework.data.mongodb.core.query.Criteria;

/**
 * Queries over an evaluation queue. The freshest-first order sorts by the earliest publication date of the sources,
 * which no stored field holds: the aggregation works it out of the sources, and a missing date sorts after every
 * date in a descending sort, as Mongo puts {@code null} lowest.
 */
final class WaitingQueries {

    private static final String POSTED = "earliestPostedAt";
    private static final String DISCOVERED = "discoveredAt";

    private WaitingQueries() {}

    /** The vacancies of the queue without a live lease. */
    static Criteria waiting(Waiting waiting) {
        return where("status").is(Keys.of(waiting.queue())).norOperator(live(waiting));
    }

    /** A lease of the queue that holds its vacancy on {@code now} with the active criteria. */
    private static Criteria live(Waiting waiting) {
        return where("lease.queue")
                .is(Keys.of(waiting.queue()))
                .and("lease.expiresAt")
                .gt(waiting.now())
                .and("lease.criteriaVersion")
                .is(waiting.criteriaVersion());
    }

    /** A lease of {@code queue} that ran out by {@code now} and after {@code since}. */
    static Criteria ranOut(String queue, Instant since, Instant now) {
        return where("status")
                .is(queue)
                .and("lease.queue")
                .is(queue)
                .and("lease.expiresAt")
                .gt(since)
                .lte(now);
    }

    /** The documents that match {@code filter}, freshest first, at most {@code limit} when it is positive. */
    static Aggregation freshestFirst(Criteria filter, int limit) {
        List<AggregationOperation> steps = new ArrayList<>(List.of(
                Aggregation.match(filter),
                Aggregation.addFields()
                        .addFieldWithValue(POSTED, AccumulatorOperators.Min.minOf("sources.postedAt"))
                        .addFieldWithValue(
                                DISCOVERED,
                                ArrayOperators.ArrayElemAt.arrayOf("history.at").elementAt(0))
                        .build(),
                Aggregation.sort(Sort.by(Direction.DESC, POSTED, DISCOVERED, "_id"))));
        if (limit > 0) {
            steps.add(Aggregation.limit(limit));
        }
        steps.add(Aggregation.project().andExclude(POSTED, DISCOVERED));
        return Aggregation.newAggregation(steps);
    }
}
