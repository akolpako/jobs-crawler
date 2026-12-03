package io.github.akolpako.jobscrawler.domain.run;

import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Instant;
import org.junit.jupiter.api.Test;

class RunStateTest {

    private static final Instant FINISHED_AT = Instant.parse("2026-11-14T08:05:00Z");

    @Test
    void finished_running_throws() {
        assertThatThrownBy(() -> new RunState.Finished(RunStatus.RUNNING, FINISHED_AT))
                .isInstanceOf(IllegalArgumentException.class);
    }
}
