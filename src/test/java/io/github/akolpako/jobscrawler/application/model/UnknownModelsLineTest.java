package io.github.akolpako.jobscrawler.application.model;

import static org.assertj.core.api.Assertions.assertThat;

import io.github.akolpako.jobscrawler.application.fake.FakeModelTables;
import io.github.akolpako.jobscrawler.domain.fixture.ModelTableFixture;
import io.github.akolpako.jobscrawler.domain.fixture.OfferedModelFixture;
import io.github.akolpako.jobscrawler.domain.model.ProviderKind;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;

@ExtendWith(OutputCaptureExtension.class)
class UnknownModelsLineTest {

    private static final String LINE = "Anthropic offers models the server does not know";

    private final UnknownModelsLine line =
            new UnknownModelsLine(new FakeModelTables(ModelTableFixture.create().build()));

    @Test
    void log_modelsOutsideTable_namesThemAtInfo(CapturedOutput output) {
        line.log(
                ProviderKind.ANTHROPIC,
                List.of(
                        OfferedModelFixture.create().build(),
                        OfferedModelFixture.of("claude-sonnet-5-7", "Claude Sonnet 5.7", "sonnet")
                                .build(),
                        OfferedModelFixture.of("claude-opus-5-7", "Claude Opus 5.7", "opus")
                                .build()));

        assertThat(output).contains("INFO", LINE + ": claude-sonnet-5-7, claude-opus-5-7");
    }

    @Test
    void log_onlyKnownAndIgnored_writesNothing(CapturedOutput output) {
        line.log(
                ProviderKind.ANTHROPIC,
                List.of(
                        OfferedModelFixture.create().build(),
                        OfferedModelFixture.of(ModelTableFixture.WITHOUT_PRICE_IGNORED, "Claude Fable 5.2", "fable")
                                .build()));

        assertThat(output).doesNotContain(LINE);
    }
}
