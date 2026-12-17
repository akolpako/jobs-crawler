package io.github.akolpako.jobscrawler.adapter.out.mongo;

import java.time.Duration;
import java.time.Instant;
import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.mapping.Document;

/**
 * The answer of a model call the server did not take whole, under the id of its {@link ModelCallDocument}. Answers
 * quote vacancies, so they are kept for a shorter time than the calls.
 */
@Document(ModelAnswerDocument.COLLECTION)
public record ModelAnswerDocument(@Id String id, String answer, Instant expireAt) {

    public static final String COLLECTION = "model_answers";

    /** How long an answer is kept. */
    public static final Duration KEPT = Duration.ofDays(30);

    public static ModelAnswerDocument of(String callId, String answer, Instant at) {
        return new ModelAnswerDocument(callId, answer, at.plus(KEPT));
    }
}
