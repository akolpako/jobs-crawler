package io.github.akolpako.jobscrawler.application.config;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import io.github.akolpako.jobscrawler.application.collect.CollectJournal;
import io.github.akolpako.jobscrawler.application.collect.SourceAdapters;
import io.github.akolpako.jobscrawler.application.collect.SourceUsage;
import io.github.akolpako.jobscrawler.application.fake.FakeCollectLock;
import io.github.akolpako.jobscrawler.application.fake.FakeLimitResets;
import io.github.akolpako.jobscrawler.application.fake.FakeRequestBudget;
import io.github.akolpako.jobscrawler.application.fake.FakeRunRepository;
import io.github.akolpako.jobscrawler.application.fake.FakeSettingsRepository;
import io.github.akolpako.jobscrawler.application.fake.FakeSourceConfigRepository;
import io.github.akolpako.jobscrawler.application.fake.FakeVacancyRepository;
import io.github.akolpako.jobscrawler.application.fake.FakeVacancySource;
import io.github.akolpako.jobscrawler.application.fake.MutableClock;
import io.github.akolpako.jobscrawler.application.port.in.collect.CollectionInProgressException;
import io.github.akolpako.jobscrawler.application.port.in.config.SourceOverview;
import io.github.akolpako.jobscrawler.application.port.in.config.SourceWithoutAdapterException;
import io.github.akolpako.jobscrawler.application.port.in.config.UnknownSourceException;
import io.github.akolpako.jobscrawler.application.shared.PipelineClock;
import io.github.akolpako.jobscrawler.domain.fixture.RunFixture;
import io.github.akolpako.jobscrawler.domain.fixture.SourceConfigFixture;
import io.github.akolpako.jobscrawler.domain.run.Run;
import io.github.akolpako.jobscrawler.domain.run.RunMark;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

class SourceLimitsResetTest {

    private static final Instant NOON_2_DEC_ZURICH = Instant.parse("2026-12-02T11:00:00Z");
    private static final LocalDate TODAY_IN_ZURICH = LocalDate.of(2026, 12, 2);
    private static final Instant HALF_HOUR_AGO = NOON_2_DEC_ZURICH.minus(Duration.ofMinutes(30));

    private final FakeSourceConfigRepository sources = new FakeSourceConfigRepository();
    private final FakeRunRepository runs = new FakeRunRepository();
    private final FakeRequestBudget budget = new FakeRequestBudget();
    private final FakeLimitResets resets = new FakeLimitResets();
    private final FakeCollectLock collectLock = new FakeCollectLock();
    private final MutableClock clock = new MutableClock(NOON_2_DEC_ZURICH);
    private final SourceLimitsReset reset = new SourceLimitsReset(
            sources,
            new SourceAdapters(List.of(new FakeVacancySource("jobsch"))),
            collectLock,
            new CollectJournal(runs, resets, clock),
            new SourceUsage(
                    runs,
                    budget,
                    resets,
                    new PipelineClock(new FakeSettingsRepository(), clock),
                    new FakeVacancyRepository()));

    @BeforeEach
    void hourIntervalAndRequestsSpentToday() {
        sources.save(SourceConfigFixture.create()
                .withId("jobsch")
                .withMinIntervalMinutes(60)
                .build());
        budget.reserve("jobsch", TODAY_IN_ZURICH, 37, 150);
    }

    @Nested
    class Reset {

        @Test
        void resetLimits_requestsSpentToday_answersNoneSpent() {
            SourceOverview overview = reset.resetLimits("jobsch");

            assertThat(overview.requestsToday()).isZero();
        }

        @Test
        void resetLimits_withinInterval_answersMayRunNow() {
            runs.insert(
                    RunFixture.collect().startedAt(HALF_HOUR_AGO).succeeded().build());

            SourceOverview overview = reset.resetLimits("jobsch");

            assertThat(overview.nextRun()).isNull();
        }

        @Test
        void resetLimits_coolingDown_answersMayRunNow() {
            runs.insert(RunFixture.collect()
                    .withRequests(1)
                    .withMarks(RunMark.BLOCKED)
                    .startedAt(HALF_HOUR_AGO)
                    .succeededAt(HALF_HOUR_AGO)
                    .build());

            SourceOverview overview = reset.resetLimits("jobsch");

            assertThat(overview.nextRun()).isNull();
        }

        @Test
        void resetLimits_known_answersTheResetTime() {
            SourceOverview overview = reset.resetLimits("jobsch");

            assertThat(overview.limitsResetAt()).isEqualTo(NOON_2_DEC_ZURICH);
        }

        @Test
        void resetLimits_known_releasesTheCollectLock() {
            reset.resetLimits("jobsch");

            assertThat(collectLock.held()).isFalse();
        }
    }

    @Nested
    class Refused {

        @Test
        void resetLimits_unknownSource_isRefused() {
            assertThatThrownBy(() -> reset.resetLimits("gone"))
                    .isInstanceOf(UnknownSourceException.class)
                    .hasMessage("Unknown source 'gone'");
        }

        @Test
        void resetLimits_sourceWithoutAdapter_isRefused() {
            sources.save(SourceConfigFixture.create().withId("indeed").build());

            assertThatThrownBy(() -> reset.resetLimits("indeed")).isInstanceOf(SourceWithoutAdapterException.class);
        }

        @Test
        void resetLimits_collectionRunning_isRefusedWithItsRuns() {
            Run running = runs.insert(RunFixture.collect().build());
            collectLock.tryAcquire();

            assertThatThrownBy(() -> reset.resetLimits("jobsch"))
                    .isInstanceOf(CollectionInProgressException.class)
                    .hasMessage("A collection is already running: runs " + running.id());
        }

        @Test
        void resetLimits_collectionRunning_writesNothing() {
            collectLock.tryAcquire();

            assertThatThrownBy(() -> reset.resetLimits("jobsch")).isInstanceOf(CollectionInProgressException.class);
            assertThat(List.of(budget.reserved("jobsch", TODAY_IN_ZURICH), resets.last("jobsch")))
                    .containsExactly(37, Optional.empty());
        }
    }
}
