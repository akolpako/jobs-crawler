package io.github.akolpako.jobscrawler.application.port.out.collect;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class SourceBadgeTest {

    @Test
    void new_valid_keepsFields() {
        assertThat(new SourceBadge("jobs.ch", "J", "#1f4fd1"))
                .extracting(SourceBadge::name, SourceBadge::letter, SourceBadge::color)
                .containsExactly("jobs.ch", "J", "#1f4fd1");
    }

    @ParameterizedTest
    @CsvSource({
        "' ', J, #1f4fd1",
        "jobs.ch, JC, #1f4fd1",
        "jobs.ch, ' ', #1f4fd1",
        "jobs.ch, J, blue",
        "jobs.ch, J, #1f4fd"
    })
    void new_invalid_throws(String name, String letter, String color) {
        assertThatThrownBy(() -> new SourceBadge(name, letter, color)).isInstanceOf(IllegalArgumentException.class);
    }
}
