package io.github.akolpako.jobscrawler.domain.run;

import java.util.List;

/**
 * Whether a source is expected to find cards: its last two complete searches found some. A search of such a source
 * that finds none is more likely a changed site than an empty market, and its run gets {@link RunMark#EMPTY}.
 *
 * @param expected whether the source's recent searches found cards
 */
public record CardsExpected(boolean expected) {

    /** How many of the latest complete searches must have found cards. */
    public static final int SEARCHES_COMPARED = 2;

    /** @param searches the source's latest complete searches, latest first, as many as {@link #SEARCHES_COMPARED} */
    public static CardsExpected after(List<Run> searches) {
        List<Run> compared = searches.stream().limit(SEARCHES_COMPARED).toList();
        return new CardsExpected(compared.size() == SEARCHES_COMPARED
                && compared.stream().allMatch(run -> run.counters().found() > 0));
    }

    /** Whether a run that found {@code found} cards in its searches answered empty where cards were expected. */
    public boolean isEmptyAnswer(int found) {
        return expected && found == 0;
    }
}
