package io.github.akolpako.jobscrawler.domain.evaluation;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import io.github.akolpako.jobscrawler.domain.evaluation.FilterResult.Step;
import io.github.akolpako.jobscrawler.domain.evaluation.FilterResult.Verdict;
import java.util.List;
import org.junit.jupiter.api.Test;

class FilterResultTest {

    private static final RuleBreach LANGUAGE = new RuleBreach("language", "German C1 required");
    private static final RuleBreach EMPLOYMENT = new RuleBreach("employment", "Contract for 6 months");

    @Test
    void new_rejectWithoutRules_throws() {
        assertThatThrownBy(() -> new FilterResult(Verdict.REJECT, List.of(), List.of(LANGUAGE), Step.FILTER))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void new_passWithRules_throws() {
        assertThatThrownBy(() -> new FilterResult(Verdict.PASS, List.of(LANGUAGE), List.of(), Step.FILTER))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void new_ruleNamedTwice_throws() {
        RuleBreach again = new RuleBreach("language", "Deutsch");

        assertThatThrownBy(() -> new FilterResult(Verdict.REJECT, List.of(LANGUAGE, again), List.of(), Step.FILTER))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void judged_confirmedRules_isRejectionKeepingTheirOrder() {
        FilterResult result = FilterResult.judged(List.of(EMPLOYMENT, LANGUAGE), List.of());

        assertThat(result)
                .extracting(FilterResult::verdict, FilterResult::ruleKeys)
                .containsExactly(Verdict.REJECT, List.of("employment", "language"));
    }

    @Test
    void judged_onlyUnconfirmedRules_isPass() {
        FilterResult result = FilterResult.judged(List.of(), List.of(LANGUAGE));

        assertThat(result.verdict()).isEqualTo(Verdict.PASS);
    }

    @Test
    void companyBlocked_companyBlockedRule_isTrue() {
        assertThat(FilterResult.COMPANY_BLOCKED.companyBlocked()).isTrue();
    }

    @Test
    void companyBlocked_twoRules_isFalse() {
        FilterResult result = FilterResult.judged(List.of(EMPLOYMENT, LANGUAGE), List.of());

        assertThat(result.companyBlocked()).isFalse();
    }
}
