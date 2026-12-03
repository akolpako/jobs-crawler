package io.github.akolpako.jobscrawler.domain.duplicate;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class TextSimilarityTest {

    private static final String POSTING = "We build payment systems in Java and Spring for banks in Switzerland.";

    @Test
    void of_sameText_isOne() {
        double similarity = TextSimilarity.of(POSTING, POSTING);

        assertThat(similarity).isEqualTo(1.0);
    }

    @Test
    void of_caseAccentsPunctuationAndLayout_doNotCount() {
        double similarity = TextSimilarity.of(
                "Wir bauen Zahlungssysteme in Zürich, mit Java.", "wir bauen zahlungssysteme\nin zurich - mit JAVA");

        assertThat(similarity).isEqualTo(1.0);
    }

    @Test
    void of_textsWithoutCommonShingle_isZero() {
        double similarity = TextSimilarity.of(
                POSTING, "Wir entwickeln Zahlungssysteme mit Java und Spring für Banken in der Schweiz.");

        assertThat(similarity).isZero();
    }

    @Test
    void of_oneWordChangedInTheMiddle_sharesShinglesAwayFromIt() {
        double similarity = TextSimilarity.of(
                "one two three four five six seven eight nine ten eleven",
                "one two three four five six zero eight nine ten eleven");

        assertThat(similarity).isCloseTo(2.0 / 12, within(1e-9));
    }

    @ParameterizedTest
    @CsvSource({"Java Spring, java spring, 1.0", "Java Spring, Java Kotlin, 0.0", "'', Java, 0.0"})
    void of_textsShorterThanAShingle_compareAsOneShingle(String first, String second, double expected) {
        double similarity = TextSimilarity.of(first, second);

        assertThat(similarity).isEqualTo(expected);
    }
}
