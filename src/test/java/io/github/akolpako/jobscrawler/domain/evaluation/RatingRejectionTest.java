package io.github.akolpako.jobscrawler.domain.evaluation;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import io.github.akolpako.jobscrawler.domain.fixture.FilterResultFixture;
import io.github.akolpako.jobscrawler.domain.shared.InvalidValueException;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class RatingRejectionTest {

    @Test
    void breach_withFound_carriesItStripped() {
        RatingRejection rejection = new RatingRejection("language", "German C1 required", " German C1 ");

        RuleBreach breach = rejection.breach();

        assertThat(breach).isEqualTo(FilterResultFixture.rule("language", "German C1 required", "German C1"));
    }

    @Test
    void breach_withoutFound_hasNone() {
        RatingRejection rejection = new RatingRejection("language", "German C1 required");

        RuleBreach breach = rejection.breach();

        assertThat(breach).isEqualTo(FilterResultFixture.rule("language", "German C1 required"));
    }

    @ParameterizedTest
    @ValueSource(strings = {"", "  "})
    void new_blankFound_throws(String found) {
        assertThatThrownBy(() -> new RatingRejection("language", "German C1 required", found))
                .isInstanceOf(InvalidValueException.class)
                .hasMessage("The finding of rule 'language' is blank: name what the vacancy shows in a few words, "
                        + "or leave found out");
    }

    @Test
    void new_foundOverThreeWordsOnAChip_isKept() {
        RatingRejection rejection = new RatingRejection("language", "German C1 required", "Fluent German at C1 level");

        assertThat(rejection.found()).isEqualTo("Fluent German at C1 level");
    }

    @Test
    void new_foundLongerThanAChip_throws() {
        String found = "Fluent German at C1 level for the daily work with all clients";

        assertThatThrownBy(() -> new RatingRejection("language", "German C1 required", found))
                .isInstanceOf(InvalidValueException.class)
                .hasMessage("The finding \"" + found + "\" is too long: words: 12, characters: 61; "
                        + "allowed are words: 3, characters: 30");
    }
}
