package io.github.akolpako.jobscrawler.domain.duplicate;

import io.github.akolpako.jobscrawler.domain.place.PlaceRelation;
import io.github.akolpako.jobscrawler.domain.place.PlaceTree;
import java.util.Objects;

/**
 * What two vacancies of one company have in common, each signal a few numbers or a word, so a decision can be told
 * in words.
 *
 * @param levelConflict both titles say a level, and not the same one
 */
public record PairSignals(
        TextOverlap text, TitleMatch title, boolean levelConflict, PlaceRelation place, ReferenceMatch reference) {

    public PairSignals {
        Objects.requireNonNull(text, "text");
        Objects.requireNonNull(title, "title");
        Objects.requireNonNull(place, "place");
        Objects.requireNonNull(reference, "reference");
    }

    public static PairSignals between(Posting one, Posting other, PlaceTree tree) {
        boolean conflict = !one.levels().isEmpty()
                && !other.levels().isEmpty()
                && !one.levels().equals(other.levels());
        return new PairSignals(
                TextOverlap.of(one.text(), other.text()),
                TitleMatch.between(one.title(), other.title()),
                conflict,
                PlaceRelation.between(one.place(), other.place(), tree),
                ReferenceMatch.between(one.references(), other.references()));
    }

    /** Negative evidence, stronger than any likeness: different reference numbers or levels. */
    public boolean veto() {
        return levelConflict || reference == ReferenceMatch.DIFFERS;
    }
}
