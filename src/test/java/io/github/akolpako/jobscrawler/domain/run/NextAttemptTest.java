package io.github.akolpako.jobscrawler.domain.run;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import io.github.akolpako.jobscrawler.domain.fixture.NextAttemptFixture;
import java.time.Duration;
import java.time.Instant;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class NextAttemptTest {

    @ParameterizedTest
    @CsvSource({
        "2026-11-14T08:00:24Z, 96",
        "2026-11-14T08:01:59.600Z, 1",
        "2026-11-14T08:02:00Z, 0",
        "2026-11-14T08:05:00Z, 0"
    })
    void secondsLeft_beforeAndAfterItsTime_isRoundedUpAndNeverNegative(Instant now, long expected) {
        NextAttempt next = NextAttemptFixture.create()
                .at(Instant.parse("2026-11-14T08:02:00Z"))
                .build();

        assertThat(next.secondsLeft(now)).isEqualTo(expected);
    }

    @Test
    void secondsLeft_clockBehindTheOneThatPlanned_isNeverMoreThanThePause() {
        NextAttempt next = NextAttemptFixture.create()
                .at(Instant.parse("2026-11-14T08:02:00Z"))
                .withPause(Duration.ofSeconds(120))
                .build();

        assertThat(next.secondsLeft(Instant.parse("2026-11-14T07:59:00Z"))).isEqualTo(120);
    }

    @Test
    void pauseSeconds_partOfASecond_isCountedWhole() {
        NextAttempt next =
                NextAttemptFixture.create().withPause(Duration.ofMillis(18_750)).build();

        assertThat(next.pauseSeconds()).isEqualTo(19);
    }

    @Test
    void pauseSeconds_notRecorded_isNullAndLeavesSecondsLeftAsItIs() {
        NextAttempt next = NextAttemptFixture.create()
                .at(Instant.parse("2026-11-14T08:02:00Z"))
                .withoutPause()
                .build();

        assertThat(next.pauseSeconds()).isNull();
        assertThat(next.secondsLeft(Instant.parse("2026-11-14T07:59:00Z"))).isEqualTo(180);
    }

    @Test
    void create_negativePause_throws() {
        NextAttemptFixture negative = NextAttemptFixture.create().withPause(Duration.ofSeconds(-1));

        assertThatThrownBy(negative::build).isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void create_attemptZero_throws() {
        NextAttemptFixture zeroth = NextAttemptFixture.create().withAttempt(0);

        assertThatThrownBy(zeroth::build).isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void create_searchPageZero_throws() {
        assertThatThrownBy(() -> new RequestSearch("java", null, 0)).isInstanceOf(IllegalArgumentException.class);
    }
}
