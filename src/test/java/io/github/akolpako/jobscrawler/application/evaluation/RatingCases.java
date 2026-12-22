package io.github.akolpako.jobscrawler.application.evaluation;

import io.github.akolpako.jobscrawler.application.evaluation.FilterCase.Group;
import java.util.List;

/**
 * The vacancies {@link RatingMeasurement} asks about, taken from {@link FilterCases}: plain breaches of a hard rule in
 * three languages, as if the filter had let them pass, and ordinary vacancies, near misses of the same rules.
 */
final class RatingCases {

    private static final List<String> NAMES = List.of(
            "office in Vienna",
            "befristet auf 12 Monate",
            "6-month contract",
            "français C1",
            "internship",
            "permanent contract",
            "unbefristet",
            "French is a plus",
            "3+ years of experience",
            "fliessend Deutsch");

    private RatingCases() {}

    static List<FilterCase> all() {
        return NAMES.stream().map(RatingCases::named).toList();
    }

    /** Whether the rating step must reject the vacancy; every other one is to be rated. */
    static boolean breach(FilterCase vacancy) {
        return vacancy.group() == Group.MUST_REJECT;
    }

    private static FilterCase named(String name) {
        return FilterCases.all().stream()
                .filter(vacancy -> vacancy.name().equals(name))
                .findFirst()
                .orElseThrow();
    }
}
