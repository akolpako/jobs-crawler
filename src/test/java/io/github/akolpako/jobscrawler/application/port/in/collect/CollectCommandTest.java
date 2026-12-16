package io.github.akolpako.jobscrawler.application.port.in.collect;

import static org.assertj.core.api.Assertions.assertThatThrownBy;

import io.github.akolpako.jobscrawler.domain.run.RunTrigger;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

class CollectCommandTest {

    @ParameterizedTest
    @EnumSource(mode = EnumSource.Mode.EXCLUDE, names = "MANUAL")
    void new_forcedByAnyoneButTheUser_isRefused(RunTrigger trigger) {
        assertThatThrownBy(() -> new CollectCommand(null, false, trigger, true))
                .isInstanceOf(IllegalArgumentException.class);
    }
}
