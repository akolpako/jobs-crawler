package io.github.akolpako.jobscrawler.application.model;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import io.github.akolpako.jobscrawler.application.fake.FakeRunRepository;
import io.github.akolpako.jobscrawler.application.fake.MutableClock;
import io.github.akolpako.jobscrawler.application.port.in.model.ModelSpending;
import io.github.akolpako.jobscrawler.domain.fixture.RunFixture;
import io.github.akolpako.jobscrawler.domain.run.CardCheckOutcome;
import io.github.akolpako.jobscrawler.domain.run.RunStage;
import io.github.akolpako.jobscrawler.domain.run.StopReason;
import io.github.akolpako.jobscrawler.domain.shared.InvalidValueException;
import java.math.BigDecimal;
import java.time.Duration;
import java.time.Instant;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class ModelUsageServiceTest {

    private static final Instant NOW = Instant.parse("2026-12-05T10:00:00Z");
    private static final Instant TEN_DAYS_AGO = NOW.minus(Duration.ofDays(10));

    private final FakeRunRepository runs = new FakeRunRepository();
    private final ModelUsageService service = new ModelUsageService(runs, new MutableClock(NOW));

    @Test
    void usage_runsOfPeriod_sumsTheirCostAndCountsUnpriced() {
        runs.insert(RunFixture.builtIn()
                .startedAt(TEN_DAYS_AGO)
                .withUsage("claude-haiku-5-5", "0.12")
                .withUsage("claude-sonnet-5-5", "0.50")
                .succeeded()
                .build());
        runs.insert(RunFixture.builtIn()
                .startedAt(NOW.minus(Duration.ofDays(2)))
                .withUsage("claude-haiku-5-5", "0.30")
                .endedAt(NOW.minus(Duration.ofDays(2)), StopReason.KEY_REJECTED, "401")
                .build());
        runs.insert(RunFixture.builtIn()
                .startedAt(NOW.minus(Duration.ofDays(1)))
                .withUsage("claude-x", null)
                .succeeded()
                .build());
        runs.insert(RunFixture.builtIn()
                .startedAt(NOW.minus(Duration.ofDays(31)))
                .withUsage("claude-haiku-5-5", "9.00")
                .succeeded()
                .build());
        runs.insert(
                RunFixture.evaluation(RunStage.FILTER).startedAt(TEN_DAYS_AGO).build());

        ModelSpending spending = service.usage(30);

        assertThat(spending).isEqualTo(new ModelSpending(30, 3, new BigDecimal("0.92"), 1));
    }

    @Test
    void usage_collectRunsOfPeriod_countsThoseWhoseCardCheckCalledAModel() {
        runs.insert(RunFixture.collect()
                .startedAt(TEN_DAYS_AGO)
                .withCardCheck()
                .withUsage("claude-haiku-5-5", "0.07")
                .succeededAt(TEN_DAYS_AGO.plusSeconds(60))
                .build());
        runs.insert(RunFixture.collect()
                .startedAt(NOW.minus(Duration.ofDays(2)))
                .withCardCheck()
                .withUsage("claude-x", null)
                .succeededAt(NOW.minus(Duration.ofDays(2)).plusSeconds(60))
                .build());
        runs.insert(RunFixture.collect()
                .startedAt(NOW.minus(Duration.ofDays(1)))
                .withCardOutcome(CardCheckOutcome.NO_KEY)
                .succeededAt(NOW.minus(Duration.ofDays(1)).plusSeconds(60))
                .build());
        runs.insert(RunFixture.collect()
                .startedAt(NOW.minus(Duration.ofHours(1)))
                .succeededAt(NOW)
                .build());

        ModelSpending spending = service.usage(30);

        assertThat(spending).isEqualTo(new ModelSpending(30, 2, new BigDecimal("0.07"), 1));
    }

    @Test
    void usage_noRuns_isZero() {
        assertThat(service.usage(7)).isEqualTo(new ModelSpending(7, 0, new BigDecimal("0.00"), 0));
    }

    @ParameterizedTest
    @ValueSource(ints = {0, 367})
    void usage_daysOutOfRange_isRefused(int days) {
        assertThatThrownBy(() -> service.usage(days))
                .isInstanceOf(InvalidValueException.class)
                .hasMessage("days must be from 1 to 366");
    }
}
