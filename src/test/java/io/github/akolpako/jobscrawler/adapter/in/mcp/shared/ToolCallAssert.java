package io.github.akolpako.jobscrawler.adapter.in.mcp.shared;

import io.github.akolpako.jobscrawler.adapter.in.mcp.shared.McpCalls.ToolCall;
import org.assertj.core.api.AbstractAssert;
import org.assertj.core.api.Assertions;
import org.springframework.test.json.JsonAssert;
import org.springframework.test.json.JsonCompareMode;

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
