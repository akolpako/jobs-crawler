package io.github.akolpako.jobscrawler.domain.config;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import io.github.akolpako.jobscrawler.domain.shared.InvalidValueException;
import java.time.Duration;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class SourceLimitsTest {

    @Test
    void minInterval_minutes_isDuration() {
        SourceLimits limits = new SourceLimits(30, 100, 1000, 360, 400);

        assertThat(limits.minInterval()).isEqualTo(Duration.ofHours(6));
    }

    @Test
    void pause_millis_isDuration() {
        SourceLimits limits = new SourceLimits(30, 100, 1500, 60, 400);

        assertThat(limits.pause()).isEqualTo(Duration.ofMillis(1500));
    }

    @Test
    void new_negativeMinInterval_throws() {
        assertThatThrownBy(() -> new SourceLimits(30, 100, 1000, -1, 400))
                .isInstanceOf(InvalidValueException.class)
                .hasMessage("minIntervalMinutes must not be negative");
    }

    @ParameterizedTest
    @ValueSource(ints = {0, -1})
    void new_requestsPerDayBelowOne_throws(int requestsPerDay) {
        assertThatThrownBy(() -> new SourceLimits(30, 100, 1000, 60, requestsPerDay))
                .isInstanceOf(InvalidValueException.class)
                .hasMessage("requestsPerDay must be at least 1");
    }
}
