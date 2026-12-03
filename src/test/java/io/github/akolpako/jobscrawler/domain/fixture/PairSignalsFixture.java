package io.github.akolpako.jobscrawler.domain.fixture;

import io.github.akolpako.jobscrawler.domain.duplicate.PairSignals;
import io.github.akolpako.jobscrawler.domain.duplicate.ReferenceMatch;
import io.github.akolpako.jobscrawler.domain.duplicate.TextOverlap;
import io.github.akolpako.jobscrawler.domain.duplicate.TitleMatch;
import io.github.akolpako.jobscrawler.domain.place.PlaceRelation;

/**
 * The signals of a pair, by default one vacancy on two sites: text contained 0.95 with lengths 0.9 apart (Jaccard
 * 0.8, 400 and 420 words), the same title, the same place, no reference numbers.
 */
public final class PairSignalsFixture {

    private double containment = 0.95;
    private double lengthRatio = 0.9;
    private int words = 400;
    private TitleMatch title = TitleMatch.SAME;
    private boolean levelConflict;
    private PlaceRelation place = PlaceRelation.SAME;
    private ReferenceMatch reference = ReferenceMatch.NONE;

    private PairSignalsFixture() {}

    public static PairSignalsFixture create() {
        return new PairSignalsFixture();
    }

    public PairSignalsFixture withContainment(double containment) {
        this.containment = containment;
        return this;
    }

    public PairSignalsFixture withLengthRatio(double lengthRatio) {
        this.lengthRatio = lengthRatio;
        return this;
    }

    /** Texts of 60 and 80 words, too short to be a signal. */
    public PairSignalsFixture withShortText() {
        this.words = 60;
        return this;
    }

    public PairSignalsFixture withTitle(TitleMatch title) {
        this.title = title;
        return this;
    }

    public PairSignalsFixture withLevelConflict() {
        this.levelConflict = true;
        return this;
    }

    public PairSignalsFixture withPlace(PlaceRelation place) {
        this.place = place;
        return this;
    }

    public PairSignalsFixture withReference(ReferenceMatch reference) {
        this.reference = reference;
        return this;
    }

    public PairSignals build() {
        TextOverlap text = new TextOverlap(containment, lengthRatio, 0.8, words, words + 20);
        return new PairSignals(text, title, levelConflict, place, reference);
    }
}
