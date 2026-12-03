package io.github.akolpako.jobscrawler.domain.evaluation;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

class BandTest {

    @ParameterizedTest
    @CsvSource({"0, RED", "49, RED", "50, YELLOW", "79, YELLOW", "80, GREEN", "100, GREEN"})
    void of_score_isTheBandHoldingIt(int score, Band band) {
        assertThat(Band.of(score)).isEqualTo(band);
    }

    @ParameterizedTest
    @ValueSource(ints = {-1, 101})
    void of_scoreOutsideTheScale_throws(int score) {
        assertThatThrownBy(() -> Band.of(score))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("A score is from 0 to 100, not " + score);
    }

    @ParameterizedTest
    @CsvSource({"-10, 0", "0, 53", "9, 100", "5, 79", "6, 84"})
    void scoreOf_presetBounds_scalesRoundingToTheNearest(int raw, int value) {
        assertThat(Score.of(raw, -10, 9)).isEqualTo(new Score(raw, value));
    }
}
