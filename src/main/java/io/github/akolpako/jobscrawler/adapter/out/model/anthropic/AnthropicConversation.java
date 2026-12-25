package io.github.akolpako.jobscrawler.adapter.out.model.anthropic;

import io.github.akolpako.jobscrawler.adapter.out.model.ProviderReply;
import io.github.akolpako.jobscrawler.adapter.out.model.ProviderRequest;
import io.github.akolpako.jobscrawler.adapter.out.model.ReplyTool;
import io.github.akolpako.jobscrawler.domain.model.TokenUsage;
import java.util.Locale;
import java.util.Optional;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;
import tools.jackson.databind.node.ArrayNode;

/**
 * The messages of one request and what follows each answer: a paused turn is sent back as it is (at most 3 times),
 * an answer cut at the limit of tokens is asked once more with twice the limit (a tool call cut there is no call),
 * an answer the provider could not bring into the schema of the tool is dropped and asked once more as it was,
 * and a model that was asked, not made, to call the tool and ended its turn without the call is asked once to call
 * it. Each time asked again is paid again and said in the log. Lives for one request.
 */
final class AnthropicConversation {

    static final int MAX_PAUSES = 3;

    /** What a model with levels of effort writes at most; a request over it is refused. */
    static final int LONGEST_ANSWER = 128_000;

    private static final Logger log = LoggerFactory.getLogger(AnthropicConversation.class);

    /** Comes with status 200 and may hold a call of the tool cut short, which is no answer. */
    private static final String SCHEMA_FAILED = "schema_enforcement_failed";

    private final String model;
    private final ReplyTool tool;
    private final JsonMapper json;
    private final ArrayNode messages;
    private int maxTokens;
    private boolean grown;
    private boolean asked;
    private boolean repeated;
    private int pauses;
    private TokenUsage usage = TokenUsage.NONE;

    AnthropicConversation(ProviderRequest request, JsonMapper json) {
        this.model = request.model();
        this.tool = request.tool();
        this.json = json;
        this.maxTokens = request.maxTokens();
        this.messages = json.createArrayNode();
        request.turns()
                .forEach(turn -> messages.addObject()
                        .put("role", turn.role().name().toLowerCase(Locale.ROOT))
                        .put("content", turn.text()));
    }

    ArrayNode messages() {
        return messages;
    }

    int maxTokens() {
        return maxTokens;
    }

    /** The last answer, or empty when the conversation goes on with the changed messages or limit. */
    Optional<ProviderReply> answered(JsonNode reply) {
        usage = usage.plus(usage(reply.path("usage")));
        String stop = AnthropicClient.string(reply.path("stop_reason"));
        JsonNode content = reply.path("content");
        if ("pause_turn".equals(stop) && pauses < MAX_PAUSES) {
            pauses++;
            messages.addObject().put("role", "assistant").set("content", content);
            return Optional.empty();
        }
        int grownLimit = Math.min(maxTokens * 2, LONGEST_ANSWER);
        if ("max_tokens".equals(stop) && !grown && grownLimit > maxTokens) {
            grown = true;
            log.info("Answer of {} cut at {} tokens: asked again with {}", model, maxTokens, grownLimit);
            maxTokens = grownLimit;
            return Optional.empty();
        }
        if (SCHEMA_FAILED.equals(stop) && !repeated) {
            repeated = true;
            log.info("Answer of {} did not fit the schema of {}: asked again", model, tool.name());
            return Optional.empty();
        }
        JsonNode input = endedTurn(stop) ? toolInput(content) : null;
        if (input == null && !tool.forced() && !asked && endedTurn(stop)) {
            asked = true;
            log.info("Answer of {} came without a call of {}: asked for the call", model, tool.name());
            if (!content.isEmpty()) {
                messages.addObject().put("role", "assistant").set("content", content);
            }
            messages.addObject().put("role", "user").put("content", askForTool(tool));
            return Optional.empty();
        }
        return Optional.of(new ProviderReply(
                input, text(content), stop == null ? "unknown" : stop, usage, json.writeValueAsString(reply)));
    }

    static String askForTool(ReplyTool tool) {
        return "Give your answer now by calling the tool " + tool.name() + ".";
    }

    private static boolean endedTurn(@Nullable String stop) {
        return !"max_tokens".equals(stop) && !"pause_turn".equals(stop) && !SCHEMA_FAILED.equals(stop);
    }

    private @Nullable JsonNode toolInput(JsonNode content) {
        for (JsonNode block : content) {
            if ("tool_use".equals(AnthropicClient.string(block.path("type")))
                    && tool.name().equals(AnthropicClient.string(block.path("name")))) {
                return block.path("input");
            }
        }
        return null;
    }

    private static String text(JsonNode content) {
        StringBuilder text = new StringBuilder();
        for (JsonNode block : content) {
            if ("text".equals(AnthropicClient.string(block.path("type")))) {
                text.append(AnthropicClient.text(block.path("text"), ""));
            }
        }
        return text.toString();
    }

    private static TokenUsage usage(JsonNode usage) {
        return new TokenUsage(
                usage.path("input_tokens").asLong(0),
                usage.path("output_tokens").asLong(0),
                usage.path("cache_creation_input_tokens").asLong(0),
                usage.path("cache_read_input_tokens").asLong(0),
                usage.path("server_tool_use").path("web_search_requests").asInt(0));
    }
}
