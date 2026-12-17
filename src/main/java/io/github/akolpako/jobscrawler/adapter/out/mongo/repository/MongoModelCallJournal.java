package io.github.akolpako.jobscrawler.adapter.out.mongo.repository;

import io.github.akolpako.jobscrawler.adapter.out.mongo.ModelAnswerDocument;
import io.github.akolpako.jobscrawler.adapter.out.mongo.ModelCallDocument;
import io.github.akolpako.jobscrawler.application.port.out.evaluation.ModelCall;
import io.github.akolpako.jobscrawler.application.port.out.evaluation.ModelCallJournal;
import org.bson.types.ObjectId;
import org.springframework.data.mongodb.core.MongoOperations;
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
}
