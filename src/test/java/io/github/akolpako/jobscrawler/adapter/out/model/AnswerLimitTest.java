package io.github.akolpako.jobscrawler.adapter.out.model;

import static org.assertj.core.api.Assertions.assertThat;

import io.github.akolpako.jobscrawler.domain.model.Effort;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.EnumSource;

class AnswerLimitTest {

    @ParameterizedTest
    @EnumSource(
            value = Effort.class,
            names = {"XHIGH", "MAX"},
            mode = EnumSource.Mode.EXCLUDE)
    void tokens_usualEffort_areTheMeasuredLimit(Effort effort) {
        assertThat(AnswerLimit.tokens(1000, effort)).isEqualTo(1000);
    }

    @Test
    void tokens_modelWithoutLevels_areTheMeasuredLimit() {
        assertThat(AnswerLimit.tokens(1000, null)).isEqualTo(1000);
    }

    @ParameterizedTest
    @CsvSource({"XHIGH, 2000", "MAX, 4000"})
    void tokens_highestEfforts_leaveRoomToThink(Effort effort, int expected) {
        assertThat(AnswerLimit.tokens(1000, effort)).isEqualTo(expected);
    }
}
