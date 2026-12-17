package io.github.akolpako.jobscrawler.domain.vacancy;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.stream.IntStream;
import org.junit.jupiter.api.Test;

class UnseenPeriodTest {

    private static final Instant LAST_SEEN = Instant.parse("2026-11-14T08:00:00Z");

    private static List<Instant> searchesEvery(Duration interval, int count) {
        return IntStream.rangeClosed(1, count)
                .mapToObj(number -> LAST_SEEN.plus(interval.multipliedBy(number)))
                .toList();
    }

    @Test
    void seenBefore_isThirtyDaysEarlier() {
        assertThat(UnseenPeriod.seenBefore(LAST_SEEN.plus(Duration.ofDays(30)))).isEqualTo(LAST_SEEN);
    }

    @Test
    void unseen_thirtyDailySearches_isUnseen() {
        assertThat(UnseenPeriod.unseen(LAST_SEEN, searchesEvery(Duration.ofDays(1), 30)))
                .isTrue();
    }

    @Test
    void unseen_twentyNineDailySearches_isNotUnseen() {
        assertThat(UnseenPeriod.unseen(LAST_SEEN, searchesEvery(Duration.ofDays(1), 29)))
                .isFalse();
    }

    @Test
    void unseen_noSearches_isNotUnseen() {
        assertThat(UnseenPeriod.unseen(LAST_SEEN, List.of())).isFalse();
    }

    @Test
    void unseen_oneSearchAfterALongPause_countsAtMostThreeDays() {
        assertThat(UnseenPeriod.unseen(LAST_SEEN, List.of(LAST_SEEN.plus(Duration.ofDays(60)))))
                .isFalse();
    }

    @Test
    void unseen_weeklySearches_needTenOfThem() {
        assertThat(List.of(
                        UnseenPeriod.unseen(LAST_SEEN, searchesEvery(Duration.ofDays(7), 9)),
                        UnseenPeriod.unseen(LAST_SEEN, searchesEvery(Duration.ofDays(7), 10))))
                .containsExactly(false, true);
    }

    @Test
    void unseen_manySearchesInOneDay_countOnlyTheTimeBetweenThem() {
        assertThat(UnseenPeriod.unseen(LAST_SEEN, searchesEvery(Duration.ofHours(1), 24 * 29)))
                .isFalse();
    }
}
