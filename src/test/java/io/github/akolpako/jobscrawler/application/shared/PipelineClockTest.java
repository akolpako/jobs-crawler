package io.github.akolpako.jobscrawler.application.shared;

import static org.assertj.core.api.Assertions.assertThat;

import io.github.akolpako.jobscrawler.application.fake.FakeSettingsRepository;
import io.github.akolpako.jobscrawler.application.fake.MutableClock;
import io.github.akolpako.jobscrawler.domain.fixture.SettingsFixture;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.ZoneOffset;
import org.junit.jupiter.api.Test;

class PipelineClockTest {

    private static final Instant HALF_PAST_11_PM_13_NOV_LOS_ANGELES = Instant.parse("2026-11-14T07:30:00Z");

    private final FakeSettingsRepository settings = new FakeSettingsRepository();
    private final PipelineClock clock =
            new PipelineClock(settings, new MutableClock(HALF_PAST_11_PM_13_NOV_LOS_ANGELES));

    @Test
    void zone_noSettings_isUtc() {
        ZoneId zone = clock.zone();

        assertThat(zone).isEqualTo(ZoneOffset.UTC);
    }

    @Test
    void zone_settings_isZoneOfSchedule() {
        settings.replace(
                SettingsFixture.create().withZone("America/Los_Angeles").build());

        ZoneId zone = clock.zone();

        assertThat(zone).isEqualTo(ZoneId.of("America/Los_Angeles"));
    }

    @Test
    void today_zoneBehindUtc_isDayOfThatZone() {
        settings.replace(
                SettingsFixture.create().withZone("America/Los_Angeles").build());

        LocalDate today = clock.today();

        assertThat(today).isEqualTo(LocalDate.of(2026, 11, 13));
    }

    @Test
    void today_zoneChanged_followsAtOnce() {
        settings.replace(
                SettingsFixture.create().withZone("America/Los_Angeles").build());
        settings.replace(SettingsFixture.create().withZone("Europe/Zurich").build());

        LocalDate today = clock.today();

        assertThat(today).isEqualTo(LocalDate.of(2026, 11, 14));
    }
}
