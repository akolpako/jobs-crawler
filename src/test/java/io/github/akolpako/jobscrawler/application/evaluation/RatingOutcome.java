package io.github.akolpako.jobscrawler.application.evaluation;

import java.util.List;

/**
 * What the rating step made of one vacancy.
 *
 * @param rules       the hard rules a rejected vacancy breaks, as stored; the server stores no quote it does not find
 *                    in the vacancy
 * @param stored      what is stored, in words: the rules with their quotes or the group with the score
 * @param first       what the first answer said of the vacancy
 * @param corrections how often the vacancy went back to the model
 * @param problems    why it went back or was given up
 */
record RatingOutcome(
        FilterCase vacancy,
        FilterRules variant,
        Verdict verdict,
        List<String> rules,
        String stored,
        First first,
        int corrections,
        List<String> problems) {

    RatingOutcome {
        rules = List.copyOf(rules);
        problems = List.copyOf(problems);
    }

    /** Whether the vacancy is rejected by the hard rule it breaks. */
    boolean rejectedByItsRule() {
        return verdict == Verdict.REJECTED && rules.contains(vacancy.rule());
    }

    /** What is stored about the vacancy after the run. */
    enum Verdict {
        RATED,
        REJECTED,
        /** The call failed or the run gave up on the vacancy. */
        MISSING
    }

    /** The verdict of the first answer. */
    enum First {
        RATE("rate"),
        REJECT("reject with rule and quote"),
        BARE_REJECT("reject without rule or quote"),
        NONE("no verdict");

        private final String title;

        First(String title) {
            this.title = title;
        }

        String title() {
            return title;
        }
    }
}
