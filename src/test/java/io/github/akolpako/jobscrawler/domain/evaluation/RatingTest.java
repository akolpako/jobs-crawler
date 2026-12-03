package io.github.akolpako.jobscrawler.domain.evaluation;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class RatingTest {

    @ParameterizedTest
    @CsvSource({"A, true", "watch, false"})
    void unscored_withoutScore_isUnscoredUnlessLegacyWatch(String group, boolean unscored) {
        Rating rating = new Rating(group, List.of(), List.of(), "Lead.", null);

        boolean actual = rating.unscored();

        assertThat(actual).isEqualTo(unscored);
    }
}
