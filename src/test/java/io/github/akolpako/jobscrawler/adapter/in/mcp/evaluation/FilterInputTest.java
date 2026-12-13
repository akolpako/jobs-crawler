package io.github.akolpako.jobscrawler.adapter.in.mcp.evaluation;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import io.github.akolpako.jobscrawler.application.port.in.evaluation.FilterSubmission;
import io.github.akolpako.jobscrawler.domain.shared.InvalidValueException;
import java.util.Arrays;
import java.util.List;
import org.junit.jupiter.api.Test;

class FilterInputTest {

    @Test
    void toSubmission_nullRule_refusesWithInvalidValue() {
        FilterInput input =
                new FilterInput("v1", "Java Engineer", "reject", Arrays.asList((RuleInput) null), List.of(), null);

        assertThatThrownBy(input::toSubmission)
                .isInstanceOf(InvalidValueException.class)
                .hasMessage("Vacancy v1: A rule of rules is empty: give its criterion and quote");
    }

    @Test
    void toSubmission_ruleOfNulls_refusesWithInvalidValue() {
        FilterInput input = new FilterInput(
                "v1", "Java Engineer", "reject", List.of(new RuleInput(null, null, null)), List.of(), null);

        assertThatThrownBy(input::toSubmission)
                .isInstanceOf(InvalidValueException.class)
                .hasMessage("Vacancy v1: A rule of rules names its hard rule in criterion");
    }

    @Test
    void toSubmission_roleLeftOut_handsOnEmptyRole() {
        FilterInput input = new FilterInput("v1", null, "pass", null, null, null);

        FilterSubmission submission = input.toSubmission();

        assertThat(submission.role()).isEmpty();
    }
}
