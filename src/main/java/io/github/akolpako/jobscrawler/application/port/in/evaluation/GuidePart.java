package io.github.akolpako.jobscrawler.application.port.in.evaluation;

import java.util.List;

/** A part of the guide on how to judge in an evaluation stage. */
public enum GuidePart {
    /** The verdicts on the hard rules. */
    FILTER,
    /** The check of a rejection by the hard rules; only the server's own run asks for it, no agent reads it. */
    FILTER_CHECK,
    /** The verdicts on the cards of vacancies before their texts are downloaded. */
    CARD_CHECK,
    /** The answers on the sites' spellings of places. */
    PLACES,
    /** The pluses, minuses, marks and summary of a rating. */
    RATING,
    /** The short brief of a company from a web search. */
    BRIEF,
    /** The translation of a rated vacancy into the main language. */
    TRANSLATION;

    /** The parts an agent of the stage follows, in this order. */
    public static List<GuidePart> of(EvaluationStage stage) {
        return switch (stage) {
            case FILTER -> List.of(FILTER, PLACES);
            case RATING -> List.of(RATING, BRIEF, TRANSLATION);
        };
    }
}
