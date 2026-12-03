package io.github.akolpako.jobscrawler.adapter.in.mcp.shared;

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.charset.StandardCharsets;
import java.util.Map;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.assertj.MockMvcTester;
import org.springframework.test.web.servlet.assertj.MvcTestResult;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/** Sends JSON-RPC messages to {@code /mcp} as an MCP client does over Streamable HTTP. */
public final class McpCalls {

    private static final JsonMapper JSON = JsonMapper.builder().build();

    private final MockMvcTester mvc;

    public McpCalls(MockMvcTester mvc) {
        this.mvc = mvc;
    }

    public MvcTestResult post(String method, Object params, HttpHeaders headers) {
        String body = JSON.writeValueAsString(Map.of("jsonrpc", "2.0", "id", 1, "method", method, "params", params));
        return mvc.post()
                .uri("/mcp")
                .headers(h -> h.addAll(headers))
                .contentType(MediaType.APPLICATION_JSON)
                .accept(MediaType.APPLICATION_JSON, MediaType.TEXT_EVENT_STREAM)
                .content(body)
                .exchange();
    }

    /** The {@code result} of a successful JSON-RPC request. */
    public JsonNode request(String method, Object params) {
        MvcTestResult response = post(method, params, new HttpHeaders());
        assertThat(response).hasStatusOk();
        JsonNode answer =
                JSON.readTree(new String(response.getResponse().getContentAsByteArray(), StandardCharsets.UTF_8));
        assertThat(answer.has("error")).as("JSON-RPC error: %s", answer).isFalse();
        return answer.get("result");
    }

    /** Calls a tool; the result's text is its JSON or its error message. */
    public ToolCall call(String tool, Map<String, ?> arguments) {
        JsonNode result = request("tools/call", Map.of("name", tool, "arguments", arguments));
        JsonNode isError = result.get("isError");
        return new ToolCall(
                tool,
                isError != null && isError.asBoolean(),
                result.get("content").get(0).get("text").asString());
    }

    public ToolCall call(String tool) {
        return call(tool, Map.of());
    }

    /**
     * @param tool  the name of the called tool
     * @param error whether the tool answered with an error result
     * @param text  the tool's JSON, or its error message
     */
    public record ToolCall(String tool, boolean error, String text) {

        public JsonNode json() {
            return JSON.readTree(text);
        }
    }
}
