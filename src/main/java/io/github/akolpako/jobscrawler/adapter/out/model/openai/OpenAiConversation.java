package io.github.akolpako.jobscrawler.adapter.out.model.openai;

import io.github.akolpako.jobscrawler.adapter.out.model.ProviderReply;
import io.github.akolpako.jobscrawler.adapter.out.model.ProviderRequest;
import io.github.akolpako.jobscrawler.adapter.out.model.ReplyTool;
import io.github.akolpako.jobscrawler.adapter.out.model.SystemBlock;
import io.github.akolpako.jobscrawler.application.port.out.model.ProviderException;
import io.github.akolpako.jobscrawler.application.port.out.model.ProviderFailure;
import io.github.akolpako.jobscrawler.domain.company.Company.WebPage;
import io.github.akolpako.jobscrawler.domain.model.TokenUsage;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;
import tools.jackson.databind.node.ArrayNode;
import tools.jackson.databind.node.ObjectNode;

/**
 * The input of one request and what follows each answer: an answer cut at the limit of tokens is asked once more with
 * twice the limit, and a model that was asked, not made, to call the tool and ended its turn without the call is made
 * to call it once. Nothing is stored at OpenAI, so what goes on a conversation sends the whole output of the model
 * back, its encrypted reasoning included. Each time asked again is paid again and said in the log. Lives for one
 * request.
 */
final class OpenAiConversation {

    static final int LONGEST_ANSWER = 128_000;

    private static final Logger log = LoggerFactory.getLogger(OpenAiConversation.class);

    private final String model;
    private final ReplyTool tool;
    private final JsonMapper json;
    private final ArrayNode input;
    private final List<WebPage> cited = new ArrayList<>();
    private final List<WebPage> searched = new ArrayList<>();
    private int maxTokens;
    private boolean forced;
    private boolean grown;
    private boolean asked;
    private TokenUsage usage = TokenUsage.NONE;

    /** @param breakpoints whether a cached block of the system prompt marks the end of what is written to the cache */
    OpenAiConversation(ProviderRequest request, boolean breakpoints, JsonMapper json) {
        this.model = request.model();
        this.tool = request.tool();
        this.json = json;
        this.maxTokens = request.maxTokens();
        this.forced = tool.forced();
        this.input = json.createArrayNode();
        for (SystemBlock block : request.system()) {
            ObjectNode content = input.addObject()
                    .put("role", "developer")
                    .putArray("content")
                    .addObject()
                    .put("type", "input_text")
                    .put("text", block.text());
            if (breakpoints && block.cached()) {
                content.putObject("prompt_cache_breakpoint").put("mode", "explicit");
            }
        }
        request.turns().forEach(turn -> message(turn.role().name().toLowerCase(Locale.ROOT), turn.text()));
    }

    ArrayNode input() {
        return input;
    }

    int maxTokens() {
        return maxTokens;
    }

    /** Whether the next call makes the model call the tool. */
    boolean forced() {
        return forced;
    }

    /** The last answer, or empty when the conversation goes on with the changed input or limit. */
    Optional<ProviderReply> answered(JsonNode reply) {
        JsonNode output = reply.path("output");
        usage = usage.plus(usage(reply.path("usage"), output));
        collectPages(output);
        String status = OpenAiClient.text(reply.path("status"), "unknown");
        if ("failed".equals(status)) {
            throw failed(reply.path("error"));
        }
        String stop = OpenAiClient.text(reply.path("incomplete_details").path("reason"), status);
        int grownLimit = Math.min(maxTokens * 2, LONGEST_ANSWER);
        if ("max_output_tokens".equals(stop) && !grown && grownLimit > maxTokens) {
            grown = true;
            log.info("Answer of {} cut at {} tokens: asked again with {}", model, maxTokens, grownLimit);
            maxTokens = grownLimit;
            return Optional.empty();
        }
        boolean ended = "completed".equals(status);
        JsonNode call = ended ? call(output) : null;
        if (ended && call == null && !forced && !asked && !hasCall(output)) {
            asked = true;
            forced = true;
            log.info("Answer of {} came without a call of {}: asked for the call", model, tool.name());
            output.forEach(input::add);
            message("user", tool.askForCall());
            return Optional.empty();
        }
        return Optional.of(new ProviderReply(
                arguments(call),
                text(output),
                stop,
                usage,
                json.writeValueAsString(reply),
                cited.isEmpty() ? searched : cited,
                List.of()));
    }

    /**
     * The pages the text of an answer cites, and those a search read: an answer that is only a call of the tool cites
     * none. A source that is no page, such as a feed of OpenAI, has no address.
     */
    private void collectPages(JsonNode output) {
        for (JsonNode item : output) {
            for (JsonNode part : item.path("content")) {
                for (JsonNode annotation : part.path("annotations")) {
                    if ("url_citation".equals(OpenAiClient.string(annotation.path("type")))) {
                        add(cited, annotation);
                    }
                }
            }
            for (JsonNode source : item.path("action").path("sources")) {
                add(searched, source);
            }
        }
    }

    private static void add(List<WebPage> pages, JsonNode page) {
        String url = OpenAiClient.string(page.path("url"));
        if (url != null) {
            pages.add(new WebPage(url, OpenAiClient.string(page.path("title"))));
        }
    }

    private void message(String role, String text) {
        input.addObject().put("role", role).put("content", text);
    }

    private static ProviderException failed(JsonNode error) {
        String code = OpenAiClient.string(error.path("code"));
        ProviderFailure failure =
                OpenAiDialect.isBilling(code, null) ? ProviderFailure.BILLING : ProviderFailure.UNAVAILABLE;
        return new ProviderException(failure, "OpenAI failed to answer: " + (code == null ? "unknown_error" : code));
    }

    private static boolean hasCall(JsonNode output) {
        for (JsonNode item : output) {
            if ("function_call".equals(OpenAiClient.string(item.path("type")))) {
                return true;
            }
        }
        return false;
    }

    private @Nullable JsonNode call(JsonNode output) {
        for (JsonNode item : output) {
            if ("function_call".equals(OpenAiClient.string(item.path("type")))
                    && tool.name().equals(OpenAiClient.string(item.path("name")))) {
                return item;
            }
        }
        return null;
    }

    /** The arguments come as a text; one that is no JSON is no call. */
    private @Nullable JsonNode arguments(@Nullable JsonNode call) {
        String text = call == null ? null : OpenAiClient.string(call.path("arguments"));
        if (text == null) {
            return null;
        }
        try {
            JsonNode arguments = json.readTree(text);
            StrictSchema.dropAbsent(arguments, tool.schema());
            return arguments;
        } catch (JacksonException e) {
            return null;
        }
    }

    private static String text(JsonNode output) {
        StringBuilder text = new StringBuilder();
        for (JsonNode item : output) {
            for (JsonNode part : item.path("content")) {
                if ("output_text".equals(OpenAiClient.string(part.path("type")))) {
                    text.append(OpenAiClient.text(part.path("text"), ""));
                }
            }
        }
        return text.toString();
    }

    /**
     * The input of OpenAI counts what was read from and written to the cache too, and its output the reasoning. A
     * search is billed for each action of the type {@code search}; opening a page it found is not.
     */
    private static TokenUsage usage(JsonNode usage, JsonNode output) {
        long read = usage.path("input_tokens_details").path("cached_tokens").asLong(0);
        long written =
                usage.path("input_tokens_details").path("cache_write_tokens").asLong(0);
        long fresh = Math.max(0, usage.path("input_tokens").asLong(0) - read - written);
        int searches = 0;
        for (JsonNode item : output) {
            if ("web_search_call".equals(OpenAiClient.string(item.path("type")))
                    && "search".equals(OpenAiClient.string(item.path("action").path("type")))) {
                searches++;
            }
        }
        return new TokenUsage(fresh, usage.path("output_tokens").asLong(0), written, read, searches);
    }
}
