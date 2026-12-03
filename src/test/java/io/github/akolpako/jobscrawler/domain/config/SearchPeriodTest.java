package io.github.akolpako.jobscrawler.domain.config;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Duration;
import java.time.Instant;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class SearchPeriodTest {

    private static final Instant NOW = Instant.parse("2026-11-21T07:00:00Z");

    @Test
    void since_noCompleteSearch_isAWeek() {
        assertThat(SearchPeriod.since(null, NOW)).isEqualTo(Duration.ofDays(7));
    }

    @ParameterizedTest
    @CsvSource({"2026-11-21T06:00:00Z, PT24H", "2026-11-19T19:00:00Z, PT36H", "2026-10-01T07:00:00Z, PT720H"})
    void since_lastSearchStart_isTimeSinceItBetweenADayAnd30Days(Instant lastSearch, Duration expected) {
        assertThat(SearchPeriod.since(lastSearch, NOW)).isEqualTo(expected);
    }
}
