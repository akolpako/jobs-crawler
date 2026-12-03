package io.github.akolpako.jobscrawler.domain.duplicate;

import static io.github.akolpako.jobscrawler.domain.fixture.PostingFixture.words;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;

import org.junit.jupiter.api.Test;

class TextOverlapTest {

    private static final String LINKEDIN_CRITERIA = """
            Seniority level: Mid-Senior level
            Employment type: Full-time
            Job function: Engineering
            Industries: Banking""";

    private static TextOverlap of(String one, String other) {
        return TextOverlap.of(ComparedText.of(one), ComparedText.of(other));
    }

    @Test
    void of_sameText_isWholeAndEven() {
        TextOverlap overlap = of(words(1, 200), words(1, 200));

        assertThat(overlap).isEqualTo(new TextOverlap(1, 1, 1, 200, 200));
    }

    @Test
    void of_longerTextAddsItsOwn_containmentDoesNotDrop() {
        TextOverlap overlap = of(words(1, 200), "Header of the site " + words(1, 200) + " Address 8000 Zürich");

        assertThat(overlap.containment()).isEqualTo(1.0);
        assertThat(overlap.jaccard()).isCloseTo(198.0 / 205, within(1e-9));
    }

    @Test
    void of_shortTextHeldWholeByALongPage_hasLengthsFarApart() {
        TextOverlap overlap = of(words(1, 120), words(1, 300));

        assertThat(overlap)
                .extracting(TextOverlap::containment, TextOverlap::lengthRatio)
                .containsExactly(1.0, 118.0 / 298);
    }

    @Test
    void of_adapterCriteriaLines_areNotCompared() {
        TextOverlap overlap = of(words(1, 200), words(1, 200) + "\n" + LINKEDIN_CRITERIA);

        assertThat(overlap).isEqualTo(new TextOverlap(1, 1, 1, 200, 200));
    }

    @Test
    void of_halfInCommon_isContainedHalf() {
        TextOverlap overlap = of(words(1, 202), words(101, 302));

        assertThat(overlap.containment()).isEqualTo(100.0 / 200);
    }

    @Test
    void enough_fewerThanAHundredWordsOnOneSide_isNot() {
        TextOverlap overlap = of(words(1, 99), words(1, 200));

        assertThat(overlap.enough()).isFalse();
    }

    @Test
    void enough_aHundredWordsOnBothSides_is() {
        TextOverlap overlap = of(words(1, 100), words(1, 200));

        assertThat(overlap.enough()).isTrue();
    }

    @Test
    void of_emptyText_isZero() {
        TextOverlap overlap = of("", words(1, 200));

        assertThat(overlap).isEqualTo(new TextOverlap(0, 0, 0, 0, 200));
    }
}
