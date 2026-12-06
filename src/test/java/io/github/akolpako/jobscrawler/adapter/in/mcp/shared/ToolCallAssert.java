package io.github.akolpako.jobscrawler.adapter.in.mcp.shared;

import io.github.akolpako.jobscrawler.adapter.in.mcp.shared.McpCalls.ToolCall;
import org.assertj.core.api.AbstractAssert;
import org.assertj.core.api.Assertions;
import org.springframework.test.json.JsonAssert;
import org.springframework.test.json.JsonCompareMode;
import tools.jackson.databind.json.JsonMapper;

public final class ToolCallAssert extends AbstractAssert<ToolCallAssert, ToolCall> {

    private ToolCallAssert(ToolCall actual) {
        super(actual, ToolCallAssert.class);
    }

    public static ToolCallAssert assertThat(ToolCall actual) {
        return new ToolCallAssert(actual);
    }

    /** Succeeded with exactly this JSON. */
    public ToolCallAssert isJson(String expected) {
        succeeded();
        JsonAssert.comparator(JsonCompareMode.STRICT).assertIsMatch(expected, actual.text());
        return this;
    }

    /** Succeeded with JSON holding at least these fields; arrays keep their order. */
    public ToolCallAssert containsJson(String expected) {
        succeeded();
        JsonAssert.comparator(JsonCompareMode.LENIENT).assertIsMatch(expected, actual.text());
        return this;
    }

    /** Succeeded with a JSON object that has none of these fields; a {@code null} field is left out of an answer. */
    public ToolCallAssert hasNoFields(String... names) {
        succeeded();
        Assertions.assertThat(
                        JsonMapper.builder().build().readTree(actual.text()).propertyNames())
                .as("fields of the answer of %s", subject())
                .doesNotContain(names);
        return this;
    }

    /** Succeeded with a JSON answer that has nothing at this JSON pointer, such as {@code /preparation/cvCheck}. */
    public ToolCallAssert hasNothingAt(String pointer) {
        succeeded();
        Assertions.assertThat(JsonMapper.builder()
                        .build()
                        .readTree(actual.text())
                        .at(pointer)
                        .isMissingNode())
                .as("%s in the answer of %s is missing", pointer, subject())
                .isTrue();
        return this;
    }

    /** Succeeded with exactly this text, not JSON. */
    public ToolCallAssert isText(String expected) {
        succeeded();
        Assertions.assertThat(actual.text()).as("answer of %s", subject()).isEqualTo(expected);
        return this;
    }

    public ToolCallAssert isError(String message) {
        isNotNull();
        Assertions.assertThat(actual.error()).as("error flag of %s", subject()).isTrue();
        Assertions.assertThat(actual.text())
                .as("error message of %s", subject())
                .isEqualTo(message);
        return this;
    }

    private void succeeded() {
        isNotNull();
        Assertions.assertThat(actual.error())
                .as("error flag of %s, which answered %s", subject(), actual.text())
                .isFalse();
    }

    private String subject() {
        String self = "tool " + actual.tool();
        return descriptionText().isEmpty() ? self : self + " (" + descriptionText() + ")";
    }
}
