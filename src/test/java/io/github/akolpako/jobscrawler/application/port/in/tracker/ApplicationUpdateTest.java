package io.github.akolpako.jobscrawler.application.port.in.tracker;

import static org.assertj.core.api.Assertions.assertThatThrownBy;

import io.github.akolpako.jobscrawler.domain.shared.InvalidValueException;
import java.util.List;
import org.junit.jupiter.api.Test;

class ApplicationUpdateTest {

    @Test
    void noChange_isRefused() {
        assertThatThrownBy(() -> new ApplicationUpdate(null, null, null, null, null, List.of()))
                .isInstanceOf(InvalidValueException.class)
                .hasMessage("Nothing to change: send an event, appliedAt, channel, salary, notePath or files");
    }
}
