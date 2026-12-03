package io.github.akolpako.jobscrawler.adapter.in.rest.duplicate;

import io.github.akolpako.jobscrawler.adapter.in.rest.shared.ApiKeys;
import io.github.akolpako.jobscrawler.domain.duplicate.CandidateStanding;
import io.github.akolpako.jobscrawler.domain.duplicate.PairSignals;
import io.github.akolpako.jobscrawler.domain.duplicate.TextOverlap;
import java.util.List;

/**
 * What the server read about a pair and where the other vacancy stood.
 *
 * @param containment the shingles in common over those of the shorter text, from 0 to 1
 * @param words       the compared words of the vacancy and of the other one
 * @param title       {@code same}, {@code compatible} or {@code different}
 * @param place       how the places relate: {@code same}, {@code contains}, {@code same_region}, {@code different},
 *                    {@code unknown} or {@code unresolved}
 * @param reference   {@code same}, {@code differs} or {@code none}
 * @param otherListed a posting of the other vacancy on the same site was seen by the search of the run
 * @param otherStatus {@code open}, {@code closed} or {@code rejected}
 */
record SignalsBody(
        double containment,
        double jaccard,
        double lengthRatio,
        List<Integer> words,
        String title,
        boolean levelConflict,
        String place,
        String reference,
        boolean sameSite,
        boolean otherListed,
        String otherStatus) {

    static SignalsBody from(PairSignals signals, CandidateStanding standing) {
        TextOverlap text = signals.text();
        return new SignalsBody(
                text.containment(),
                text.jaccard(),
                text.lengthRatio(),
                List.of(text.words(), text.otherWords()),
                ApiKeys.of(signals.title()),
                signals.levelConflict(),
                ApiKeys.of(signals.place()),
                ApiKeys.of(signals.reference()),
                standing.sameSite(),
                standing.seen(),
                ApiKeys.of(standing.status()));
    }
}
