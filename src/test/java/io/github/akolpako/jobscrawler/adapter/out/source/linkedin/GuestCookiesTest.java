package io.github.akolpako.jobscrawler.adapter.out.source.linkedin;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Instant;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class GuestCookiesTest {

    private static final Instant NOW = Instant.parse("2026-12-02T08:00:00Z");

    private final GuestCookies cookies = new GuestCookies();

    @Test
    void pairs_nothingSet_isEmpty() {
        assertThat(cookies.pairs()).isEmpty();
    }

    @Test
    void take_cookies_areSentBackAsSetInOrder() {
        cookies.take(
                List.of("bcookie=\"v=2&abc\"; Domain=.linkedin.com; Path=/; Secure", "lidc=\"b=VB\"; Path=/"), NOW);

        assertThat(cookies.pairs()).containsExactly("bcookie=\"v=2&abc\"", "lidc=\"b=VB\"");
    }

    @Test
    void take_sameNameAgain_keepsTheNewValue() {
        cookies.take(List.of("lidc=old", "JSESSIONID=\"ajax:1\""), NOW);

        cookies.take(List.of("lidc=new"), NOW);

        assertThat(cookies.pairs()).containsExactly("lidc=new", "JSESSIONID=\"ajax:1\"");
    }

    @ParameterizedTest
    @ValueSource(
            strings = {
                "lidc=gone; Max-Age=0",
                "lidc=gone; max-age=-1",
                "lidc=gone; Expires=Thu, 01 Jan 1970 00:00:00 GMT"
            })
    void take_expired_dropsTheCookie(String expiring) {
        cookies.take(List.of("lidc=kept", "bcookie=b"), NOW);

        cookies.take(List.of(expiring), NOW);

        assertThat(cookies.pairs()).containsExactly("bcookie=b");
    }

    @ParameterizedTest
    @ValueSource(strings = {"", "novalue", "=nameless; Path=/"})
    void take_withoutName_isSkipped(String broken) {
        cookies.take(List.of(broken), NOW);

        assertThat(cookies.pairs()).isEmpty();
    }

    @Test
    void take_futureExpiry_keepsTheCookie() {
        cookies.take(List.of("bcookie=b; Expires=Fri, 01 Dec 2028 00:00:00 GMT"), NOW);

        assertThat(cookies.pairs()).containsExactly("bcookie=b");
    }
}
