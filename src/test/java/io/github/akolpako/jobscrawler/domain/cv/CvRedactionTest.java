package io.github.akolpako.jobscrawler.domain.cv;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

class CvRedactionTest {

    @ParameterizedTest
    @CsvSource(
            delimiter = '|',
            value = {
                "Mail alex.example@example.com today|Mail [email] today",
                "Call +41 79 123 45 67 now|Call [phone] now",
                "Call 079 123 45 67 now|Call [phone] now",
                "See https://example.com/alex for more|See [link] for more",
                "See www.example.com/alex for more|See [link] for more",
                "See linkedin.com/in/alex-example for more|See [link] for more",
            })
    void redact_contact_isReplacedByItsMark(String text, String expected) {
        assertThat(CvRedaction.redact(text)).isEqualTo(expected);
    }

    @ParameterizedTest
    @ValueSource(strings = {"+41 79 ", "079 "})
    void redact_phone_isReplacedByItsMark(String prefix) {
        assertThat(CvRedaction.redact("Call " + prefix + "000 00 00 now")).isEqualTo("Call [phone] now");
    }

    @Test
    void redact_periodsAndYears_stay() {
        assertThat(CvRedaction.redact("01/2019 - 03/2021 at Example Systems AG, 2015-2018"))
                .isEqualTo("01/2019 - 03/2021 at Example Systems AG, 2015-2018");
    }

    @Test
    void redact_longText_isCutToTheLimit() {
        assertThat(CvRedaction.redact("a".repeat(30_001))).hasSize(30_000);
    }
}
