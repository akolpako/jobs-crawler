package io.github.akolpako.jobscrawler.adapter.out.model.gemini;

import io.github.akolpako.jobscrawler.adapter.out.model.ProviderCapabilities;
import io.github.akolpako.jobscrawler.adapter.out.model.ProviderClient;
import io.github.akolpako.jobscrawler.adapter.out.model.ProviderReply;
import io.github.akolpako.jobscrawler.adapter.out.model.ProviderRequest;
import io.github.akolpako.jobscrawler.adapter.out.model.ReplyTool;
import io.github.akolpako.jobscrawler.adapter.out.model.SystemBlock;
import io.github.akolpako.jobscrawler.adapter.out.model.http.HttpClients;
import io.github.akolpako.jobscrawler.adapter.out.model.http.Patience;
import io.github.akolpako.jobscrawler.adapter.out.model.http.Pauses;
import io.github.akolpako.jobscrawler.adapter.out.model.http.ProviderHttp;
import io.github.akolpako.jobscrawler.application.port.out.model.ProviderException;
import io.github.akolpako.jobscrawler.application.port.out.model.ProviderFailure;
import io.github.akolpako.jobscrawler.application.shared.Sleeper;
import io.github.akolpako.jobscrawler.domain.model.Effort;
import io.github.akolpako.jobscrawler.domain.model.ModelLifecycle;
import io.github.akolpako.jobscrawler.domain.model.OfferedModel;
import io.github.akolpako.jobscrawler.domain.model.ProviderAccess;
import io.github.akolpako.jobscrawler.domain.model.ProviderKind;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.function.Function;
import java.util.regex.Pattern;
import org.jspecify.annotations.Nullable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.http.client.HttpClientSettings;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;
import tools.jackson.databind.node.ObjectNode;

/** The Interactions API of Google Gemini, asked to store nothing. */
@Component
@EnableConfigurationProperties(GeminiProperties.class)
public class GeminiClient implements ProviderClient {

    static final int MAX_BATCH_TEXT = 30_000;

    private static final int PAGE = 1000;

    /**
     * A general model of Gemini 3 or later, or of the line that has a name in place of a number; the list of Google
     * holds ids of every kind.
     */
    private static final Pattern GENERAL = Pattern.compile("gemini-(helium|([3-9]|[1-9]\\d+)(\\D.*)?)");

    private static final Pattern VARIANT = Pattern.compile(
            "-(audio|live|tts|image|embedding|robotics|transcribe|translate|computer-use|customtools|omni|decision)(-|$)"
                    + "|-latest$|-\\d{2}-\\d{2,4}$|-\\d{3}$");

    private final ProviderHttp http;
    private final ProviderHttp searching;
    private final ProviderHttp quick;
    private final Duration quickTimeout;
    private final JsonMapper json;
    private final Clock clock;

    @Autowired
    public GeminiClient(
            RestClient.Builder builder,
            HttpClientSettings settings,
            GeminiProperties properties,
            JsonMapper json,
            Clock clock) {
        HttpClients usual =
                HttpClients.to(properties.address(), builder, settings, properties.connect(), properties.read());
        HttpClients brief =
                HttpClients.to(properties.address(), builder, settings, properties.connect(), properties.quick());
        Pauses pauses = new Pauses(Thread::sleep);
        this.http = new ProviderHttp(new GeminiDialect(false), usual, json, pauses, clock);
        this.searching = new ProviderHttp(new GeminiDialect(true), usual, json, pauses, clock);
        this.quick = new ProviderHttp(new GeminiDialect(false), brief, json, pauses, clock);
        this.quickTimeout = properties.quick();
        this.json = json;
        this.clock = clock;
    }

    /**
     * @param builder bound to the API, with nothing else to add
     * @param poll    how often a pause asks whether the call was given up
     */
    GeminiClient(RestClient.Builder builder, JsonMapper json, Sleeper sleeper, Duration poll, Clock clock) {
        HttpClients clients = HttpClients.always(builder.build());
        Pauses pauses = new Pauses(sleeper, poll);
        this.http = new ProviderHttp(new GeminiDialect(false), clients, json, pauses, clock);
        this.searching = new ProviderHttp(new GeminiDialect(true), clients, json, pauses, clock);
        this.quick = http;
        this.quickTimeout = GeminiProperties.QUICK;
        this.json = json;
        this.clock = clock;
    }

    @Override
    public ProviderKind provider() {
        return ProviderKind.GEMINI;
    }

    @Override
    public ProviderCapabilities capabilities() {
        return new ProviderCapabilities(true, true, MAX_BATCH_TEXT);
    }

    @Override
    public List<OfferedModel> models(ProviderAccess access) {
        return allPages(path -> http.get(access, path));
    }

    // Every page has the timeout to itself, and none is asked once the whole list has taken that long.
    @Override
    public List<OfferedModel> modelsQuickly(ProviderAccess access) {
        Instant deadline = clock.instant().plus(quickTimeout);
        return allPages(path -> {
            if (!clock.instant().isBefore(deadline)) {
                throw new ProviderException(
                        ProviderFailure.UNAVAILABLE, "Google Gemini took too long to give the list of models");
            }
            return quick.getOnce(access, path);
        });
    }

    private List<OfferedModel> allPages(Function<String, JsonNode> ask) {
        List<OfferedModel> models = new ArrayList<>();
        String token = null;
        while (true) {
            String path = "/v1beta/models?pageSize=" + PAGE
                    + (token == null ? "" : "&pageToken=" + URLEncoder.encode(token, StandardCharsets.UTF_8));
            JsonNode page = ask.apply(path);
            for (JsonNode model : page.path("models")) {
                OfferedModel offered = model(model);
                if (offered != null) {
                    models.add(offered);
                }
            }
            String next = string(page.path("nextPageToken"));
            if (next == null || next.isEmpty()) {
                return List.copyOf(models);
            }
            if (next.equals(token)) {
                throw new ProviderException(
                        ProviderFailure.UNAVAILABLE, "Google Gemini gave the same page of models twice");
            }
            token = next;
        }
    }

    /**
     * Google names no efforts, no web search and no retirement of a model; the table of the server knows the efforts of
     * the usual ones.
     */
    private static @Nullable OfferedModel model(JsonNode model) {
        String name = text(model.path("name"), "");
        String id = name.startsWith("models/") ? name.substring("models/".length()) : name;
        if (!GENERAL.matcher(id).matches() || VARIANT.matcher(id).find() || !generates(model)) {
            return null;
        }
        return new OfferedModel(
                id, text(model.path("displayName"), id), null, ModelLifecycle.ACTIVE, null, null, List.of());
    }

    private static boolean generates(JsonNode model) {
        for (JsonNode method : model.path("supportedGenerationMethods")) {
            if ("generateContent".equals(string(method))) {
                return true;
            }
        }
        return false;
    }

    @Override
    public ProviderReply send(ProviderAccess access, ProviderRequest request) {
        GeminiConversation conversation = new GeminiConversation(request, json);
        Duration timeout = request.timeout();
        Patience patience = new Patience(
                request.cancel(), timeout == null ? null : clock.instant().plus(timeout));
        ProviderHttp through = request.webSearches() == null ? http : searching;
        while (true) {
            JsonNode reply = through.post(access, "/v1beta/interactions", body(request, conversation), patience);
            Optional<ProviderReply> last = conversation.answered(reply);
            if (last.isPresent()) {
                return last.get();
            }
        }
    }

    // Google has no parameter that limits the searches of a request: they are counted as they come.
    private ObjectNode body(ProviderRequest request, GeminiConversation conversation) {
        ReplyTool tool = request.tool();
        boolean searches = request.webSearches() != null;
        ObjectNode body = json.createObjectNode();
        body.put("model", request.model()).put("store", false);
        String system = system(request, searches);
        if (!system.isEmpty()) {
            body.put("system_instruction", system);
        }
        body.set("input", conversation.input());
        ObjectNode config = body.putObject("generation_config");
        config.put("max_output_tokens", conversation.maxTokens());
        Effort effort = request.effort();
        if (effort != null) {
            config.put("thinking_level", effort.name().toLowerCase(Locale.ROOT));
        }
        if (searches) {
            body.putArray("tools").addObject().put("type", "google_search");
            body.putObject("response_format")
                    .put("type", "text")
                    .put("mime_type", "application/json")
                    .set("schema", tool.schema());
            return body;
        }
        body.putArray("tools")
                .addObject()
                .put("type", "function")
                .put("name", tool.name())
                .put("description", tool.description())
                .set("parameters", tool.schema());
        if (conversation.forced()) {
            ObjectNode allowed = config.putObject("tool_choice").putObject("allowed_tools");
            allowed.put("mode", "any").putArray("tools").add(tool.name());
        } else {
            config.put("tool_choice", "auto");
        }
        return body;
    }

    private static String system(ProviderRequest request, boolean searches) {
        List<String> blocks =
                new ArrayList<>(request.system().stream().map(SystemBlock::text).toList());
        if (searches) {
            blocks.add("There is no tool " + request.tool().name()
                    + " to call here: your answer is its input itself, as JSON and nothing else.");
        }
        return String.join("\n\n", blocks);
    }

    static @Nullable String string(JsonNode node) {
        return node.isString() ? node.stringValue() : null;
    }

    static String text(JsonNode node, String fallback) {
        return node.isString() ? node.stringValue() : fallback;
    }
}
