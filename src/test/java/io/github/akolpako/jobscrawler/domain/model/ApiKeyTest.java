package io.github.akolpako.jobscrawler.domain.model;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import io.github.akolpako.jobscrawler.domain.shared.InvalidValueException;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class ApiKeyTest {

    private static final String KEY = "sk-test-0000000000000000AbCd";

    @ParameterizedTest
    @ValueSource(
            strings = {
                "sk-test-00000000000",
                "sk-test-00000000 00000000AbCd",
                "sk-test-0000000000000000AbCd\n",
                "sk-test-00000000000000Äbcd"
            })
    void create_badForm_isRefusedWithoutValue(String value) {
        assertThatThrownBy(() -> new ApiKey(value))
                .isInstanceOf(InvalidValueException.class)
                .hasMessage("The key must be 20 to 300 printable ASCII characters without spaces");
    }

    @Test
    void create_longerThan300_isRefused() {
        assertThatThrownBy(() -> new ApiKey("k".repeat(301))).isInstanceOf(InvalidValueException.class);
    }

    @ParameterizedTest
    @ValueSource(ints = {20, 300})
    void create_lengthAtBound_isKept(int length) {
        ApiKey key = new ApiKey("k".repeat(length));

        assertThat(key.value()).hasSize(length);
    }

    @Test
    void hint_key_isLastFourCharacters() {
        assertThat(new ApiKey(KEY).hint()).isEqualTo("AbCd");
    }

    @Test
    void toString_key_showsOnlyHint() {
        assertThat(new ApiKey(KEY)).hasToString("ApiKey[…AbCd]");
    }
}
