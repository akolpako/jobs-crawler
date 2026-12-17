package io.github.akolpako.jobscrawler.adapter.out.mongo.repository;

import io.github.akolpako.jobscrawler.adapter.out.mongo.ModelAnswerDocument;
import io.github.akolpako.jobscrawler.adapter.out.mongo.ModelCallDocument;
import io.github.akolpako.jobscrawler.application.port.out.evaluation.ModelCall;
import io.github.akolpako.jobscrawler.application.port.out.evaluation.ModelCallJournal;
import io.github.akolpako.jobscrawler.application.port.out.evaluation.RecordedCall;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import org.bson.types.ObjectId;
import org.springframework.data.domain.Sort;
import org.springframework.data.mongodb.core.MongoOperations;
import org.springframework.data.mongodb.core.query.Criteria;
import org.springframework.data.mongodb.core.query.Query;
import org.springframework.stereotype.Repository;

/** The journal of model calls in {@code model_calls}, the answers kept in {@code model_answers}; TTL indexes end both. */
@Repository
public class MongoModelCallJournal implements ModelCallJournal {

    private final MongoOperations mongo;

    public MongoModelCallJournal(MongoOperations mongo) {
        this.mongo = mongo;
    }

    @Override
    public void record(ModelCall call) {
        String id = new ObjectId().toHexString();
        mongo.insert(ModelCallDocument.from(id, call));
        String answer = call.answer();
        if (answer != null) {
            mongo.insert(ModelAnswerDocument.of(id, answer, call.at()));
        }
    }

    @Override
    public List<RecordedCall> findByRun(String runId) {
        Query ofRun = Query.query(Criteria.where("runId").is(runId)).with(Sort.by("at", "_id"));
        return mongo.find(ofRun, ModelCallDocument.class).stream()
                .map(ModelCallDocument::toRecorded)
                .toList();
    }

    /** The TTL index removes an answer some time after it is due, so the time is checked too. */
    @Override
    public Optional<String> findAnswer(String runId, String callId, Instant at) {
        Query ofRun = Query.query(Criteria.where("_id").is(callId).and("runId").is(runId));
        if (!mongo.exists(ofRun, ModelCallDocument.class)) {
            return Optional.empty();
        }
        return Optional.ofNullable(mongo.findById(callId, ModelAnswerDocument.class))
                .filter(kept -> kept.expireAt().isAfter(at))
                .map(ModelAnswerDocument::answer);
    }
}
