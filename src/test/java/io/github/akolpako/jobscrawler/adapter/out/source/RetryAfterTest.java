package io.github.akolpako.jobscrawler.adapter.out.source;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.http.HttpHeaders;

class RetryAfterTest {

    private static final Instant NOW = Instant.parse("2026-11-21T21:10:00Z");
    private static final Clock CLOCK = Clock.fixed(NOW, ZoneOffset.UTC);

    @Test
    void of_secondsWithSpaces_countsFromNow() {
        assertThat(RetryAfter.of(retryAfter(" 120 "), CLOCK)).isEqualTo(Instant.parse("2026-11-21T21:12:00Z"));
    }

    @Test
    void of_noHeader_isNull() {
        assertThat(RetryAfter.of(new HttpHeaders(), CLOCK)).isNull();
    }

    @ParameterizedTest
    @ValueSource(strings = {"-5", "1.5", "", "99999999999999999999", "22 Nov 2026", "Sun, 22 Nov 2026 25:10:00 GMT"})
    void of_unreadable_isNull(String value) {
        assertThat(RetryAfter.of(retryAfter(value), CLOCK)).isNull();
    }

    private static HttpHeaders retryAfter(String value) {
        HttpHeaders headers = new HttpHeaders();
        headers.set(HttpHeaders.RETRY_AFTER, value);
        return headers;
    }
}
