package io.github.akolpako.jobscrawler.domain.run;

import java.util.stream.IntStream;

/**
 * What the steps of a run of the built-in evaluation stored.
 *
 * @param passed         vacancies that passed the hard rules
 * @param filtered       vacancies the hard rules rejected
 * @param places         spellings of places answered and taken
 * @param rated          vacancies rated
 * @param ratingRejected vacancies the rating found failing a hard rule after all
 * @param briefs         briefs of companies written
 * @param briefsSkipped  briefs a company needed and the run did not write: the provider or the model cannot search
 *                       the web, the provider refused the search, or the model wrote none
 * @param translated     texts of vacancies translated, or found in the main language already
 */
public record BuiltInCounters(
        int passed,
        int filtered,
        int places,
        int rated,
        int ratingRejected,
        int briefs,
        int briefsSkipped,
        int translated) {

    public static final BuiltInCounters ZERO = new BuiltInCounters(0, 0, 0);

    public BuiltInCounters {
        if (IntStream.of(passed, filtered, places, rated, ratingRejected, briefs, briefsSkipped, translated)
                .anyMatch(count -> count < 0)) {
            throw new IllegalArgumentException("Counters must not be negative");
        }
    }

    /** Vacancies the filter and the rating decided on. */
    public int evaluated() {
        return passed + filtered + rated + ratingRejected;
    }

    /** What the filter stored. */
    public BuiltInCounters(int passed, int filtered, int places) {
        this(passed, filtered, places, 0, 0, 0, 0, 0);
    }

    /** What the rating stored. */
    public static BuiltInCounters rating(int rated, int ratingRejected) {
        return new BuiltInCounters(0, 0, 0, rated, ratingRejected, 0, 0, 0);
    }

    /** What the briefs came to. */
    public static BuiltInCounters briefs(int written, int skipped) {
        return new BuiltInCounters(0, 0, 0, 0, 0, written, skipped, 0);
    }

    /** What the translations came to. */
    public static BuiltInCounters translations(int translated) {
        return new BuiltInCounters(0, 0, 0, 0, 0, 0, 0, translated);
    }

    public BuiltInCounters plus(BuiltInCounters more) {
        return new BuiltInCounters(
                passed + more.passed,
                filtered + more.filtered,
                places + more.places,
                rated + more.rated,
                ratingRejected + more.ratingRejected,
                briefs + more.briefs,
                briefsSkipped + more.briefsSkipped,
                translated + more.translated);
    }
}
