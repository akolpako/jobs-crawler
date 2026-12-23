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

    private static final TownFile OUTDATED = new TownFile("RU", new TownFile.State.Ready(NOW, 2500, true), 3L);

    @Test
    void outdated_isDueAtOnce() {
        assertThat(OUTDATED.due(NOW)).isTrue();
    }

    @Test
    void failed_reloadingOutdatedTowns_keepsThemReadyAndOutdated() {
        TownFile failed = OUTDATED.reloading(NOW).failed(NOW, "no answer");

        assertThat(failed).isEqualTo(OUTDATED);
    }

    @Test
    void broken_reloadingOutdatedTowns_isFailed() {
        TownFile broken = OUTDATED.reloading(NOW).broken(NOW, "no space");

        assertThat(broken.state()).isEqualTo(new TownFile.State.Failed(NOW, "no space"));
    }

    @Test
    void reloading_stoppedDownloadOfOutdatedTowns_isStillOutdated() {
        TownFile again = OUTDATED.reloading(NOW).reloading(NOW.plus(TownFile.LEASE));

        assertThat(again.outdated()).isTrue();
    }

    @Test
    void ready_afterReloadingOutdatedTowns_isUpToDate() {
        TownFile ready = OUTDATED.reloading(NOW).ready(NOW, 200000);

        assertThat(ready.outdated()).isFalse();
    }
}
