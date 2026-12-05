package io.github.akolpako.jobscrawler.domain.run;

/**
 * What the steps of a run of the built-in evaluation stored.
 *
 * @param passed   vacancies that passed the hard rules
 * @param filtered vacancies the hard rules rejected
 * @param places   spellings of places answered and taken
 */
public record BuiltInCounters(int passed, int filtered, int places) {

    public static final BuiltInCounters ZERO = new BuiltInCounters(0, 0, 0);

    public BuiltInCounters {
        if (passed < 0 || filtered < 0 || places < 0) {
            throw new IllegalArgumentException("Counters must not be negative");
        }
    }

    public BuiltInCounters plus(BuiltInCounters more) {
        return new BuiltInCounters(passed + more.passed, filtered + more.filtered, places + more.places);
    }
}
