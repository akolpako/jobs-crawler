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
 * @param translationsSkipped texts of vacancies that needed a translation and got none: no model for it, or the
 *                       provider or the server did not take one
 * @param ratedAfterPassing vacancies the rating decided on that the filter of the same run had passed: counted in
 *                       {@code passed} and again in {@code rated} or {@code ratingRejected}
 */
public record BuiltInCounters(
        int passed,
        int filtered,
        int places,
        int rated,
        int ratingRejected,
        int briefs,
        int briefsSkipped,
        int translated,
        int translationsSkipped,
        int ratedAfterPassing) {

    public static final BuiltInCounters ZERO = new BuiltInCounters(0, 0, 0);

    public BuiltInCounters {
        if (IntStream.of(
                        passed,
                        filtered,
                        places,
                        rated,
                        ratingRejected,
                        briefs,
                        briefsSkipped,
                        translated,
                        translationsSkipped,
                        ratedAfterPassing)
                .anyMatch(count -> count < 0)) {
            throw new IllegalArgumentException("Counters must not be negative");
        }
    }

    /** Vacancies the filter or the rating decided on, each once. */
    public int evaluated() {
        return passed + filtered + rated + ratingRejected - ratedAfterPassing;
    }

    /** What the filter stored. */
    public BuiltInCounters(int passed, int filtered, int places) {
        this(passed, filtered, places, 0, 0, 0, 0, 0, 0, 0);
    }

    /** What the rating stored, of it {@code ratedAfterPassing} vacancies the filter of the same run had passed. */
    public static BuiltInCounters rating(int rated, int ratingRejected, int ratedAfterPassing) {
        return new BuiltInCounters(0, 0, 0, rated, ratingRejected, 0, 0, 0, 0, ratedAfterPassing);
    }

    /** What the briefs came to. */
    public static BuiltInCounters briefs(int written, int skipped) {
        return new BuiltInCounters(0, 0, 0, 0, 0, written, skipped, 0, 0, 0);
    }

    /** What the translations came to. */
    public static BuiltInCounters translations(int translated, int skipped) {
        return new BuiltInCounters(0, 0, 0, 0, 0, 0, 0, translated, skipped, 0);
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
                translated + more.translated,
                translationsSkipped + more.translationsSkipped,
                ratedAfterPassing + more.ratedAfterPassing);
    }
}
