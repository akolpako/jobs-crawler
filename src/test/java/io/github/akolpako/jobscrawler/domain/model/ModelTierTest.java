package io.github.akolpako.jobscrawler.domain.model;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class ModelTierTest {

    @ParameterizedTest
    @CsvSource({"ECONOMY, BALANCED", "BALANCED, QUALITY", "QUALITY, QUALITY"})
    void stepUp_givesNextTierCappedAtQuality(ModelTier tier, ModelTier expected) {
        assertThat(tier.stepUp()).isEqualTo(expected);
    }
}
