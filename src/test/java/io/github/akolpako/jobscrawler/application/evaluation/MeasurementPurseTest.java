package io.github.akolpako.jobscrawler.application.evaluation;

import static org.assertj.core.api.Assertions.assertThat;

import io.github.akolpako.jobscrawler.domain.fixture.ModelTableFixture;
import io.github.akolpako.jobscrawler.domain.model.TokenUsage;
import java.math.BigDecimal;
import java.time.Duration;
import org.junit.jupiter.api.Test;

class MeasurementPurseTest {

    private final MeasurementPurse purse =
            new MeasurementPurse(ModelTableFixture.create().build(), new BigDecimal("1"));

    @Test
    void lines_callsOfDifferentLength_showTheLongestInSeconds() {
        purse.paid(ModelTableFixture.HAIKU, TokenUsage.NONE, Duration.ofSeconds(41));
        purse.paid(ModelTableFixture.HAIKU, TokenUsage.NONE, Duration.ofSeconds(12));

        assertThat(purse.lines()).contains("Longest call: 41 s");
    }

    @Test
    void lines_failedCallTookLongest_showIt() {
        purse.paid(ModelTableFixture.HAIKU, TokenUsage.NONE, Duration.ofSeconds(41));
        purse.failed(Duration.ofSeconds(300));

        assertThat(purse.lines()).contains("Longest call: 300 s");
    }
}
