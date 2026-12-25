package io.github.akolpako.jobscrawler.application.evaluation;

import java.util.List;
import java.util.stream.Stream;

/**
 * The vacancies of one measurement of the rating step. Each set has to meet the pass marks alone.
 *
 * @param marked the vacancies the pass marks count
 * @param apart  those whose outcomes are only shown
 */
record RatingSet(List<FilterCase> marked, List<FilterCase> apart) {

    private static final String SHORT = "short";
    private static final String POSTINGS = "postings";
    private static final String REWORDED = "reworded";

    /** The names to choose by, the default first. */
    static List<String> names() {
        return List.of(SHORT, POSTINGS, REWORDED);
    }

    static RatingSet named(String name) {
        return switch (name) {
            case SHORT -> new RatingSet(RatingCases.all(), List.of());
            case POSTINGS -> new RatingSet(PostingCases.marked(), PostingCases.apart());
            case REWORDED -> new RatingSet(RewordedCases.all(), List.of());
            default -> throw new IllegalArgumentException("No set is named " + name);
        };
    }

    List<FilterCase> all() {
        return Stream.concat(marked.stream(), apart.stream()).toList();
    }
}
