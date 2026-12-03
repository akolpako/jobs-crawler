package io.github.akolpako.jobscrawler.domain.duplicate;

import static org.assertj.core.api.Assertions.assertThat;

import io.github.akolpako.jobscrawler.domain.duplicate.TextChunk.Kind;
import org.junit.jupiter.api.Test;

class TextComparisonTest {

    @Test
    void of_sharedRunOfWords_isCommonOnBothSidesAndTheRestOwn() {
        TextComparison comparison = TextComparison.of("We build Java payment systems.", "Java payment systems in Bern");

        assertThat(comparison.chunks())
                .containsExactly(new TextChunk(0, 8, Kind.OWN), new TextChunk(9, 29, Kind.COMMON));
        assertThat(comparison.otherChunks())
                .containsExactly(new TextChunk(0, 20, Kind.COMMON), new TextChunk(21, 28, Kind.OWN));
    }

    @Test
    void of_wordsAloneInCommon_areOwn() {
        TextComparison comparison = TextComparison.of("Java and Spring", "Spring or Java");

        assertThat(comparison.chunks()).containsExactly(new TextChunk(0, 15, Kind.OWN));
    }

    @Test
    void of_accentsAndCase_markTheSpansAsWritten() {
        TextComparison comparison = TextComparison.of("Team in Zürich Nord", "team in zurich");

        assertThat(comparison.chunks())
                .containsExactly(new TextChunk(0, 14, Kind.COMMON), new TextChunk(15, 19, Kind.OWN));
    }

    @Test
    void of_adapterLine_isSkipped() {
        TextComparison comparison =
                TextComparison.of("Java payment team\nEmployment type: Full-time", "Java payment team");

        assertThat(comparison.chunks())
                .containsExactly(new TextChunk(0, 17, Kind.COMMON), new TextChunk(18, 44, Kind.SKIPPED));
    }

    @Test
    void of_overlap_isTheOneOfTheCheck() {
        TextComparison comparison = TextComparison.of("We build Java payment systems.", "Java payment systems in Bern");

        assertThat(comparison.overlap()).isEqualTo(new TextOverlap(1.0 / 3, 1, 0.2, 5, 5));
    }

    @Test
    void of_emptyText_hasNoChunks() {
        TextComparison comparison = TextComparison.of("", "Java payment systems");

        assertThat(comparison.chunks()).isEmpty();
        assertThat(comparison.otherChunks()).containsExactly(new TextChunk(0, 20, Kind.OWN));
    }
}
