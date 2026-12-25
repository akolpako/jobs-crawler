package io.github.akolpako.jobscrawler.domain.model;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import io.github.akolpako.jobscrawler.domain.fixture.AiSettingsFixture;
import io.github.akolpako.jobscrawler.domain.shared.InvalidValueException;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.EnumSource;

class AiSettingsTest {

    @ParameterizedTest
    @CsvSource(textBlock = """
            HARD_RULES,      UNSET
            RATING,          UNSET
            CARD_CHECK,      OFF
            REJECTION_CHECK, OFF
            COMPANY_BRIEFS,  OFF
            TRANSLATION,     OFF
            CV_REVIEW,       OFF
            CV_FIT,          OFF
            """)
    void empty_task_isUnsetWhenRequiredAndOffOtherwise(AiTask task, ChoiceKind expected) {
        assertThat(AiSettings.EMPTY.choice(task).kind()).isEqualTo(expected);
    }

    @ParameterizedTest
    @CsvSource(textBlock = """
            HARD_RULES, Evaluation: hard rules: this task cannot be switched off
            RATING,     Evaluation: rating: this task cannot be switched off
            """)
    void with_requiredTaskOff_isRefusedWithTheTask(AiTask task, String message) {
        AiSettings settings = AiSettingsFixture.create().build();

        assertThatThrownBy(() -> settings.with(task, new TaskChoice.Off()))
                .isInstanceOf(InvalidValueException.class)
                .hasMessage(message);
    }

    @Test
    void with_optionalTaskUnset_isRefusedWithTheTask() {
        AiSettings settings = AiSettingsFixture.create().build();

        assertThatThrownBy(() -> settings.with(AiTask.TRANSLATION, new TaskChoice.Unset()))
                .isInstanceOf(InvalidValueException.class)
                .hasMessageStartingWith("Evaluation: translation: the choice is incomplete");
    }

    @ParameterizedTest
    @EnumSource(ModelTier.class)
    void tier_allTasksOnItButTheOffOnes_isThatTier(ModelTier tier) {
        AiSettings settings = AiSettingsFixture.create().withTier(tier).build();

        assertThat(settings.tier()).isEqualTo(tier);
    }

    @Test
    void tier_oneTaskOnAnother_isNone() {
        AiSettings settings = AiSettingsFixture.create()
                .withTier(ModelTier.ECONOMY)
                .with(AiTask.RATING, new TaskChoice.Preset(ModelTier.QUALITY))
                .build();

        assertThat(settings.tier()).isNull();
    }
}
