package io.github.akolpako.jobscrawler.domain.evaluation;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class RatingVerdictTest {

    @ParameterizedTest
    @ValueSource(
            strings = {
                "placeholder",
                " Placeholder. ",
                "\"PLACEHOLDER\"",
                "[placeholder]",
                "<placeholder>",
                "«tbd»",
                "TBD",
                "tba",
                "ToDo:",
                "N/A",
                "(n/a)",
                "n.a.",
                "NA",
                "None",
                "null",
                "summary",
                "xxx",
                "",
                " ",
                "...",
                "-",
                "\"\"",
                "42"
            })
    void isFillerSummary_fillerOrNoLetter_isTrue(String summary) {
        boolean actual = RatingVerdict.isFillerSummary(summary);

        assertThat(actual).isTrue();
    }

    @ParameterizedTest
    @ValueSource(
            strings = {
                "Fits",
                "Ok",
                "A placeholder ad without a stack",
                "Todo app for a bank",
                "None of the pluses applies",
                "Placeholder, TBD",
                "n/a: agency post",
                "Подходит",
                "Passt."
            })
    void isFillerSummary_lineWithOtherWords_isFalse(String summary) {
        boolean actual = RatingVerdict.isFillerSummary(summary);

        assertThat(actual).isFalse();
    }
}
