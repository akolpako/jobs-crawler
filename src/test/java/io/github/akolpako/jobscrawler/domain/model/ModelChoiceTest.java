package io.github.akolpako.jobscrawler.domain.model;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import io.github.akolpako.jobscrawler.domain.shared.InvalidValueException;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class ModelChoiceTest {

    @Test
    void of_autoWithTier_isAuto() {
        ModelChoice choice = ModelChoice.of(ModelMode.AUTO, ModelTier.ECONOMY, null, null);

        assertThat(choice).isEqualTo(new ModelChoice.Auto(ModelTier.ECONOMY));
    }

    @Test
    void of_manualWithBothModels_isManual() {
        ModelChoice choice = ModelChoice.of(ModelMode.MANUAL, null, "claude-haiku-5-5", "claude-opus-5-5");

        assertThat(choice).isEqualTo(new ModelChoice.Manual("claude-haiku-5-5", "claude-opus-5-5"));
    }

    @ParameterizedTest
    @CsvSource(textBlock = """
            AUTO,   ,         ,
            AUTO,   BALANCED, claude-haiku-5-5,
            AUTO,   BALANCED, ,                 claude-opus-5-5
            MANUAL, ,         claude-haiku-5-5,
            MANUAL, ,         ,                 claude-opus-5-5
            MANUAL, QUALITY,  claude-haiku-5-5, claude-opus-5-5
            """)
    void of_wrongCombination_isRefused(
            ModelMode mode, @Nullable ModelTier tier, @Nullable String smallModel, @Nullable String largeModel) {
        assertThatThrownBy(() -> ModelChoice.of(mode, tier, smallModel, largeModel))
                .isInstanceOf(InvalidValueException.class)
                .hasMessage(
                        "The choice of models is incomplete: auto takes a tier and no models, manual takes smallModel and largeModel and no tier");
    }

    @Test
    void manual_blankModel_isRefused() {
        assertThatThrownBy(() -> new ModelChoice.Manual(" ", "claude-opus-5-5"))
                .isInstanceOf(InvalidValueException.class)
                .hasMessage("smallModel must not be blank and may have at most this many characters: 100");
    }

    @Test
    void manual_modelLongerThan100_isRefused() {
        assertThatThrownBy(() -> new ModelChoice.Manual("claude-haiku-5-5", "m".repeat(101)))
                .isInstanceOf(InvalidValueException.class)
                .hasMessage("largeModel must not be blank and may have at most this many characters: 100");
    }

    @Test
    void manual_modelOf100_isKept() {
        ModelChoice.Manual choice = new ModelChoice.Manual("claude-haiku-5-5", "m".repeat(100));

        assertThat(choice.largeModel()).hasSize(100);
    }
}
