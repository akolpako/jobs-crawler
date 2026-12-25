package io.github.akolpako.jobscrawler.domain.model;

import static io.github.akolpako.jobscrawler.domain.fixture.ModelRefFixture.anthropic;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import io.github.akolpako.jobscrawler.domain.shared.InvalidValueException;
import java.util.stream.Stream;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.MethodSource;

class TaskChoiceTest {

    static Stream<Arguments> complete() {
        return Stream.of(
                Arguments.of(ChoiceKind.UNSET, null, null, null, new TaskChoice.Unset()),
                Arguments.of(ChoiceKind.OFF, null, null, null, new TaskChoice.Off()),
                Arguments.of(
                        ChoiceKind.PRESET, ModelTier.ECONOMY, null, null, new TaskChoice.Preset(ModelTier.ECONOMY)),
                Arguments.of(
                        ChoiceKind.FIXED,
                        null,
                        "claude-opus-5-5",
                        Effort.HIGH,
                        new TaskChoice.Fixed(anthropic("claude-opus-5-5"), Effort.HIGH)),
                Arguments.of(
                        ChoiceKind.FIXED,
                        null,
                        "claude-opus-5-5",
                        null,
                        new TaskChoice.Fixed(anthropic("claude-opus-5-5"), null)));
    }

    @ParameterizedTest
    @MethodSource("complete")
    void of_whatTheKindTakes_isTheChoice(
            ChoiceKind kind,
            @Nullable ModelTier tier,
            @Nullable String model,
            @Nullable Effort effort,
            TaskChoice expected) {
        TaskChoice choice = TaskChoice.of(AiTask.RATING, kind, tier, refOf(model), effort);

        assertThat(choice).isEqualTo(expected);
        assertThat(choice.kind()).isEqualTo(kind);
    }

    @ParameterizedTest
    @CsvSource(textBlock = """
            UNSET,  ECONOMY, ,
            UNSET,  ,        claude-opus-5-5,
            OFF,    ,        ,                HIGH
            PRESET, ,        ,
            PRESET, ECONOMY, claude-opus-5-5,
            PRESET, ECONOMY, ,                HIGH
            FIXED,  ,        ,
            FIXED,  ,        ,                HIGH
            FIXED,  ECONOMY, claude-opus-5-5, HIGH
            """)
    void of_wrongCombination_isRefusedWithTheTask(
            ChoiceKind kind, @Nullable ModelTier tier, @Nullable String model, @Nullable Effort effort) {
        assertThatThrownBy(() -> TaskChoice.of(AiTask.RATING, kind, tier, refOf(model), effort))
                .isInstanceOf(InvalidValueException.class)
                .hasMessage(
                        "Evaluation: rating: the choice is incomplete: preset takes a tier, fixed takes provider and model, unset is only for a task that cannot be off");
    }

    private static @Nullable ModelRef refOf(@Nullable String model) {
        return model == null ? null : anthropic(model);
    }
}
