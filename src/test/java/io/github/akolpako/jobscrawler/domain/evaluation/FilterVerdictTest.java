package io.github.akolpako.jobscrawler.domain.evaluation;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import io.github.akolpako.jobscrawler.domain.evaluation.FilterResult.Verdict;
import io.github.akolpako.jobscrawler.domain.fixture.FilterResultFixture;
import io.github.akolpako.jobscrawler.domain.shared.InvalidValueException;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;

class FilterVerdictTest {

    private static final RuleBreach LANGUAGE = FilterResultFixture.rule("language", "German C1 required");
    private static final RuleBreach EMPLOYMENT = FilterResultFixture.rule("employment", "Contract for 6 months");

    @Test
    void new_rejectWithTwoRules_keepsThemInOrder() {
        FilterVerdict verdict = new FilterVerdict(Verdict.REJECT, List.of(EMPLOYMENT, LANGUAGE), List.of());

        assertThat(verdict.rules()).containsExactly(EMPLOYMENT, LANGUAGE);
    }

    @Test
    void new_twoRulesQuotingTheSameSentence_isAccepted() {
        RuleBreach sameSentence = FilterResultFixture.rule("employment", "German C1 required");

        FilterVerdict verdict = new FilterVerdict(Verdict.REJECT, List.of(LANGUAGE, sameSentence), List.of());

        assertThat(verdict.rules()).containsExactly(LANGUAGE, sameSentence);
    }

    @Test
    void new_rejectWithoutRules_throws() {
        assertThatThrownBy(() -> new FilterVerdict(Verdict.REJECT, List.of(), List.of()))
                .isInstanceOf(InvalidValueException.class)
                .hasMessage("A rejection names every hard rule that fails in rules");
    }

    @Test
    void new_passWithRules_throws() {
        assertThatThrownBy(() -> new FilterVerdict(Verdict.PASS, List.of(LANGUAGE), List.of()))
                .isInstanceOf(InvalidValueException.class)
                .hasMessage("A pass names no rule; unclear rules go to marks");
    }

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = " ")
    void new_ruleWithoutQuote_throws(String quote) {
        List<RuleBreach> rules = List.of(LANGUAGE, FilterResultFixture.rule("employment", quote));

        assertThatThrownBy(() -> new FilterVerdict(Verdict.REJECT, rules, List.of()))
                .isInstanceOf(InvalidValueException.class)
                .hasMessage("Rule 'employment' has no quote: copy the sentence that shows it");
    }

    @Test
    void new_ruleNamedTwice_throws() {
        List<RuleBreach> rules = List.of(LANGUAGE, FilterResultFixture.rule("language", "Deutsch"));

        assertThatThrownBy(() -> new FilterVerdict(Verdict.REJECT, rules, List.of()))
                .isInstanceOf(InvalidValueException.class)
                .hasMessage("Rule 'language' is named twice");
    }

    @Test
    void new_ruleWithFound_keepsItStripped() {
        List<RuleBreach> rules = List.of(FilterResultFixture.rule("language", "German C1 required", " German C1 "));

        FilterVerdict verdict = new FilterVerdict(Verdict.REJECT, rules, List.of());

        assertThat(verdict.rules())
                .containsExactly(FilterResultFixture.rule("language", "German C1 required", "German C1"));
    }

    @ParameterizedTest
    @ValueSource(strings = {"", "  "})
    void new_ruleWithBlankFound_throws(String found) {
        List<RuleBreach> rules = List.of(LANGUAGE, FilterResultFixture.rule("employment", "Contract", found));

        assertThatThrownBy(() -> new FilterVerdict(Verdict.REJECT, rules, List.of()))
                .isInstanceOf(InvalidValueException.class)
                .hasMessage("The finding of rule 'employment' is blank: name what the vacancy shows in a few words, "
                        + "or leave found out");
    }

    @ParameterizedTest
    @CsvSource(
            delimiter = '|',
            value = {
                "Fluent German at C1 level for the daily work with all clients|The finding \"Fluent German at C1 "
                        + "level for the daily work with all clients\" is too long: words: 12, characters: 61; "
                        + "allowed are words: 3, characters: 30",
                "Deutschkenntnisse-Verhandlungssicher-Muttersprachniveau-Pflicht|The finding "
                        + "\"Deutschkenntnisse-Verhandlungssicher-Muttersprachniveau-Pflicht\" is too "
                        + "long: words: 1, characters: 63; allowed are words: 3, characters: 30"
            })
    void new_ruleWithFoundTooLong_throws(String found, String message) {
        List<RuleBreach> rules = List.of(FilterResultFixture.rule("language", "German C1 required", found));

        assertThatThrownBy(() -> new FilterVerdict(Verdict.REJECT, rules, List.of()))
                .isInstanceOf(InvalidValueException.class)
                .hasMessage(message);
    }
}
