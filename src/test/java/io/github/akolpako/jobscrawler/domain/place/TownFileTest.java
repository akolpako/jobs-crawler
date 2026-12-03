package io.github.akolpako.jobscrawler.domain.place;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Duration;
import java.time.Instant;
import org.junit.jupiter.api.Test;

class TownFileTest {

    private static final Instant NOW = Instant.parse("2026-11-24T08:00:00Z");

    @Test
    void loading_withinItsLease_isNotDue() {
        assertThat(TownFile.loading("CH", NOW).due(NOW.plus(Duration.ofMinutes(14))))
                .isFalse();
    }

    @Test
    void loading_pastItsLease_isDueAndSeenAsFailed() {
        TownFile stopped = TownFile.loading("CH", NOW);

        Instant later = NOW.plus(Duration.ofMinutes(15));

        assertThat(stopped.due(later)).isTrue();
        assertThat(stopped.seen(later))
                .isEqualTo(new TownFile.State.Failed(later, "the download stopped with the server"));
    }

    @Test
    void ready_isDueAfterNinetyDays() {
        TownFile ready = TownFile.loading("CH", NOW).ready(NOW, 13200);

        assertThat(ready.due(NOW.plus(Duration.ofDays(89)))).isFalse();
        assertThat(ready.due(NOW.plus(Duration.ofDays(90)))).isTrue();
    }

    @Test
    void failed_isDue() {
        assertThat(TownFile.loading("CH", NOW).failed(NOW, "no answer").due(NOW))
                .isTrue();
    }
}
