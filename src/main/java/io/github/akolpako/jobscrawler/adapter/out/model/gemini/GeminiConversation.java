package io.github.akolpako.jobscrawler.adapter.out.model.gemini;

import io.github.akolpako.jobscrawler.adapter.out.model.ProviderReply;
import io.github.akolpako.jobscrawler.adapter.out.model.ProviderRequest;
import io.github.akolpako.jobscrawler.adapter.out.model.ProviderTurn;
import io.github.akolpako.jobscrawler.adapter.out.model.ReplyTool;
import io.github.akolpako.jobscrawler.application.port.out.model.ProviderException;
import io.github.akolpako.jobscrawler.application.port.out.model.ProviderFailure;
import io.github.akolpako.jobscrawler.domain.company.Company.WebPage;
import io.github.akolpako.jobscrawler.domain.model.TokenUsage;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.regex.Pattern;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;
import tools.jackson.databind.node.ArrayNode;

/**
 * The steps of one request and what follows each answer: an answer cut at the limit of tokens is asked once more with
 * twice the limit, and a model that was asked, not made, to give its answer and ended its turn without it is asked
 * once more. Nothing is stored at Google, so what goes on a conversation sends all the steps of the model back, with
 * the signatures of its thoughts. A request that searches the web takes its answer as JSON in the shape of the tool,
 * not as a call: only a text carries the pages it rests on. Each time asked again is paid again and said in the log.
 * Lives for one request.
 */
final class GeminiConversation {

    static final int LONGEST_ANSWER = 65_536;

    private static final Logger log = LoggerFactory.getLogger(GeminiConversation.class);

    /** Why Google held an answer back: asking again for the same gets the same. */
    private static final Set<String> BLOCKED =
            Set.of("safety", "recitation", "language", "prohibited_content", "spii", "blocklist", "content_blocked");

    /** From Gemini 4 on what is written to the cache is billed above the input, and no count says how much that was. */
    private static final Pattern BILLS_CACHE_WRITES = Pattern.compile("gemini-(helium|[4-9]|\\d{2,})(\\D.*)?");

    private final String model;
    private final ReplyTool tool;
    private final boolean searching;
    private final JsonMapper json;
    private final ArrayNode input;
    private final List<WebPage> cited = new ArrayList<>();
    private final List<String> suggestions = new ArrayList<>();
    private int maxTokens;
    private boolean forced;
    private boolean grown;
    private boolean asked;
    private TokenUsage usage = TokenUsage.NONE;

    GeminiConversation(ProviderRequest request, JsonMapper json) {
        this.model = request.model();
        this.tool = request.tool();
        this.searching = request.webSearches() != null;
        this.json = json;
        this.maxTokens = request.maxTokens();
        this.forced = tool.forced();
        this.input = json.createArrayNode();
        request.turns()
                .forEach(turn ->
                        step(turn.role() == ProviderTurn.Role.USER ? "user_input" : "model_output", turn.text()));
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
        JsonNode steps = reply.path("steps");
        usage = usage.plus(usage(reply.path("usage")));
        collect(steps);
        String status = GeminiClient.text(reply.path("status"), "unknown");
        String error = errorOf(reply.path("errors"));
        boolean blocked = error != null && BLOCKED.contains(error);
        if ("failed".equals(status) && error == null) {
            throw new ProviderException(ProviderFailure.UNAVAILABLE, "Google Gemini failed to answer");
        }
        String stop = error == null ? status : error;
        int grownLimit = Math.min(maxTokens * 2, LONGEST_ANSWER);
        if ("incomplete".equals(status) && error == null && !grown && grownLimit > maxTokens) {
            grown = true;
            log.info("Answer of {} cut at {} tokens: asked again with {}", model, maxTokens, grownLimit);
            maxTokens = grownLimit;
            return Optional.empty();
        }
        boolean ended = "completed".equals(status) || "requires_action".equals(status);
        JsonNode answer = ended ? answer(steps) : null;
        if (ended && answer == null && !blocked && !forced && !asked && !hasCall(steps)) {
            asked = true;
            forced = true;
            log.info("Answer of {} came without what {} takes: asked for it", model, tool.name());
            steps.forEach(input::add);
            step("user_input", searching ? "Give your answer now as JSON in the requested format." : tool.askForCall());
            return Optional.empty();
        }
        return Optional.of(new ProviderReply(
                answer, text(steps), stop, usage, json.writeValueAsString(reply), cited, suggestions));
    }

    /** The code of the first error, without the address it may come as. */
    private static @Nullable String errorOf(JsonNode errors) {
        JsonNode first = errors.path(0);
        String code = GeminiClient.string(first.path("code"));
        if (code == null) {
            code = GeminiClient.string(first.path("type"));
        }
        return code == null ? null : code.substring(code.lastIndexOf('/') + 1);
    }

    /**
     * The pages the text of an answer cites, and the suggestions of Google for a search, which Google asks to show with
     * what rests on it.
     */
    private void collect(JsonNode steps) {
        for (JsonNode step : steps) {
            cite(step);
            if ("google_search_result".equals(typeOf(step))) {
                suggest(step);
            }
        }
    }

    private void cite(JsonNode step) {
        for (JsonNode part : step.path("content")) {
            for (JsonNode annotation : part.path("annotations")) {
                String url = GeminiClient.string(annotation.path("url"));
                if (url != null && "url_citation".equals(GeminiClient.string(annotation.path("type")))) {
                    cited.add(new WebPage(url, GeminiClient.string(annotation.path("title"))));
                }
            }
        }
    }

    private void suggest(JsonNode step) {
        for (JsonNode result : step.path("result")) {
            String suggestion = GeminiClient.string(result.path("search_suggestions"));
            if (suggestion != null) {
                suggestions.add(suggestion);
            }
        }
    }

    private void step(String type, String text) {
        input.addObject()
                .put("type", type)
                .putArray("content")
                .addObject()
                .put("type", "text")
                .put("text", text);
    }

    private static @Nullable String typeOf(JsonNode step) {
        return GeminiClient.string(step.path("type"));
    }

    private static boolean hasCall(JsonNode steps) {
        for (JsonNode step : steps) {
            if ("function_call".equals(typeOf(step))) {
                return true;
            }
        }
        return false;
    }

    private @Nullable JsonNode answer(JsonNode steps) {
        if (searching) {
            return object(text(steps));
        }
        for (JsonNode step : steps) {
            if ("function_call".equals(typeOf(step))
                    && tool.name().equals(GeminiClient.string(step.path("name")))
                    && step.path("arguments").isObject()) {
                return step.path("arguments");
            }
        }
        return null;
    }

    private @Nullable JsonNode object(String text) {
        try {
            JsonNode node = json.readTree(text);
            return node.isObject() ? node : null;
        } catch (JacksonException e) {
            return null;
        }
    }

    private static String text(JsonNode steps) {
        StringBuilder text = new StringBuilder();
        for (JsonNode step : steps) {
            if ("model_output".equals(typeOf(step))) {
                for (JsonNode part : step.path("content")) {
                    text.append(GeminiClient.text(part.path("text"), ""));
                }
            }
        }
        return text.toString();
    }

    /**
     * The input of Gemini counts what was read from the cache too; what a tool brought into the context is counted as
     * input, and the thoughts, which are billed as output, as output.
     */
    private TokenUsage usage(JsonNode usage) {
        long read = usage.path("total_cached_tokens").asLong(0);
        long fresh = Math.max(0, usage.path("total_input_tokens").asLong(0) - read)
                + usage.path("total_tool_use_tokens").asLong(0);
        long output = usage.path("total_output_tokens").asLong(0)
                + usage.path("total_thought_tokens").asLong(0);
        int searches = 0;
        for (JsonNode tools : usage.path("grounding_tool_count")) {
            if ("google_search".equals(GeminiClient.string(tools.path("type")))) {
                searches += tools.path("count").asInt(0);
            }
        }
        boolean writes = BILLS_CACHE_WRITES.matcher(model).matches();
        return new TokenUsage(writes ? 0 : fresh, output, writes ? fresh : 0, read, searches);
    }
}
