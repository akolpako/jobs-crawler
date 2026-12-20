package io.github.akolpako.jobscrawler.adapter.in.scheduler;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

import io.github.akolpako.jobscrawler.application.port.in.collect.CollectUseCase;
import io.github.akolpako.jobscrawler.application.port.in.config.ConfigureUseCase;
import io.github.akolpako.jobscrawler.domain.config.Schedule;
import io.github.akolpako.jobscrawler.domain.fixture.SettingsFixture;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Optional;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;

class CollectSchedulerTest {

    private static final Schedule DAILY_AT_SEVEN_IN_ZURICH = new Schedule(true, "0 0 7 * * *", "Europe/Zurich");
    private static final Instant SEVEN_IN_ZURICH_IN_UTC = Instant.parse("2026-11-16T06:00:00Z");

    @Nested
    class Due {

        @ParameterizedTest
        @CsvSource({
            "2026-11-16T06:00:00Z,      2026-11-16T06:00:00Z",
            "2026-11-16T06:00:00.300Z,  2026-11-16T06:00:00Z",
            "2026-11-16T06:04:59Z,      2026-11-16T06:00:00Z"
        })
        void due_withinWindowAfterMoment_returnsMoment(Instant now, Instant due) {
            assertThat(CollectScheduler.due(DAILY_AT_SEVEN_IN_ZURICH, now)).isEqualTo(due);
        }

        @ParameterizedTest
        @CsvSource({"2026-11-16T05:59:59Z", "2026-11-16T06:05:00Z", "2026-11-16T07:00:00Z"})
        void due_outsideWindow_returnsNull(Instant now) {
            assertThat(CollectScheduler.due(DAILY_AT_SEVEN_IN_ZURICH, now)).isNull();
        }

        @Test
        void due_severalMomentsInWindow_returnsLatest() {
            Schedule everyMinute = new Schedule(true, "0 * * * * *", "Europe/Zurich");

            assertThat(CollectScheduler.due(everyMinute, Instant.parse("2026-11-16T06:03:20Z")))
                    .isEqualTo(Instant.parse("2026-11-16T06:03:00Z"));
        }

        @Test
        void due_summerTime_followsZone() {
            assertThat(CollectScheduler.due(DAILY_AT_SEVEN_IN_ZURICH, Instant.parse("2026-07-01T05:00:10Z")))
                    .isEqualTo(Instant.parse("2026-07-01T05:00:00Z"));
        }

        @Test
        void due_invalidCron_throws() {
            Schedule invalid = new Schedule(true, "every day", "Europe/Zurich");

            assertThatThrownBy(() -> CollectScheduler.due(invalid, SEVEN_IN_ZURICH_IN_UTC))
                    .isInstanceOf(IllegalArgumentException.class);
        }
    }

    @Nested
    class Switch {

        private final ApplicationContextRunner runner = new ApplicationContextRunner()
                .withUserConfiguration(CollectScheduler.class, ServerScheduleConfiguration.class)
                .withBean(ConfigureUseCase.class, () -> mock(ConfigureUseCase.class))
                .withBean(CollectUseCase.class, () -> mock(CollectUseCase.class))
                .withBean(Clock.class, Clock::systemUTC);

        @Test
        void context_propertyTrue_hasScheduler() {
            runner.withPropertyValues(CollectScheduler.PROPERTY + "=true")
                    .run(context -> assertThat(context).hasSingleBean(CollectScheduler.class));
        }

        @Test
        void context_propertyMissing_hasNoScheduler() {
            runner.run(context -> assertThat(context).doesNotHaveBean(CollectScheduler.class));
        }

        @ParameterizedTest
        @ValueSource(booleans = {true, false})
        void serverSchedule_propertySet_runsAsItSays(boolean enabled) {
            runner.withPropertyValues(CollectScheduler.PROPERTY + "=" + enabled)
                    .run(context -> assertThat(
                                    context.getBean(ServerSchedule.class).runs())
                            .isEqualTo(enabled));
        }

        @Test
        void serverSchedule_propertyMissing_doesNotRun() {
            runner.run(context ->
                    assertThat(context.getBean(ServerSchedule.class).runs()).isFalse());
        }
    }

    @Nested
    class Tick {

        private final ConfigureUseCase configure = mock(ConfigureUseCase.class);
        private final CollectUseCase collect = mock(CollectUseCase.class);

        private void tickAt(Instant now, Schedule schedule) {
            given(configure.settings())
                    .willReturn(Optional.of(
                            SettingsFixture.create().withSchedule(schedule).build()));
            new CollectScheduler(configure, collect, Clock.fixed(now, ZoneOffset.UTC)).tick();
        }

        @Test
        void tick_due_startsScheduledCollectionForMoment() {
            tickAt(SEVEN_IN_ZURICH_IN_UTC.plusMillis(200), DAILY_AT_SEVEN_IN_ZURICH);

            verify(collect).startScheduled(SEVEN_IN_ZURICH_IN_UTC);
        }

        @Test
        void tick_notDue_startsNothing() {
            tickAt(SEVEN_IN_ZURICH_IN_UTC.plusSeconds(3600), DAILY_AT_SEVEN_IN_ZURICH);

            verify(collect, never()).startScheduled(any());
        }

        @Test
        void tick_scheduleOff_startsNothing() {
            tickAt(SEVEN_IN_ZURICH_IN_UTC, new Schedule(false, "0 0 7 * * *", "Europe/Zurich"));

            verify(collect, never()).startScheduled(any());
        }

        @Test
        void tick_invalidCron_startsNothing() {
            tickAt(SEVEN_IN_ZURICH_IN_UTC, new Schedule(true, "every day", "Europe/Zurich"));

            verify(collect, never()).startScheduled(any());
        }

        @Test
        void tick_notConfigured_startsNothing() {
            given(configure.settings()).willReturn(Optional.empty());

            new CollectScheduler(configure, collect, Clock.fixed(SEVEN_IN_ZURICH_IN_UTC, ZoneOffset.UTC)).tick();

            verify(collect, never()).startScheduled(any());
        }
    }
}
