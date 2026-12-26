package io.github.akolpako.jobscrawler.adapter.out.model.openai;

import io.github.akolpako.jobscrawler.adapter.out.model.ProviderCapabilities;
import io.github.akolpako.jobscrawler.adapter.out.model.ProviderClient;
import io.github.akolpako.jobscrawler.adapter.out.model.ProviderReply;
import io.github.akolpako.jobscrawler.adapter.out.model.ProviderRequest;
import io.github.akolpako.jobscrawler.adapter.out.model.ReplyTool;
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
import java.time.LocalDate;
import java.time.format.DateTimeParseException;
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
import tools.jackson.databind.node.ArrayNode;
import tools.jackson.databind.node.ObjectNode;

/** The Responses API of OpenAI, asked to store nothing. */
@Component
@EnableConfigurationProperties(OpenAiProperties.class)
public class OpenAiClient implements ProviderClient {

    static final int MAX_BATCH_TEXT = 30_000;

    private static final int PAGE = 1000;

    /**
     * A general model of GPT-5 or later, which reasons as every request here asks; the list of OpenAI holds ids of
     * every kind.
     */
    private static final Pattern GENERAL = Pattern.compile("gpt-([5-9]|[1-9]\\d+)(\\D.*)?");

    private static final Pattern VARIANT = Pattern.compile(
            "-(audio|chat|realtime|live|transcribe|tts|translate|voice|image|search|instruct)(-|$)|-\\d{4}(-\\d{2}-\\d{2})?$");

    /** From GPT-5.6 on a request says itself what is written to the cache. */
    private static final Pattern BREAKPOINTS = Pattern.compile("gpt-(5\\.([6-9]|\\d{2,})|([6-9]|\\d{2,}))(\\D.*)?");

    private final ProviderHttp http;
    private final ProviderHttp quick;
    private final Duration quickTimeout;
    private final JsonMapper json;
    private final Clock clock;

    @Autowired
    public OpenAiClient(
            RestClient.Builder builder,
            HttpClientSettings settings,
            OpenAiProperties properties,
            JsonMapper json,
            Clock clock) {
        OpenAiDialect dialect = new OpenAiDialect();
        HttpClients usual =
                HttpClients.to(properties.address(), builder, settings, properties.connect(), properties.read());
        HttpClients brief =
                HttpClients.to(properties.address(), builder, settings, properties.connect(), properties.quick());
        this.http = new ProviderHttp(dialect, usual, json, new Pauses(Thread::sleep), clock);
        this.quick = new ProviderHttp(dialect, brief, json, new Pauses(Thread::sleep), clock);
        this.quickTimeout = properties.quick();
        this.json = json;
        this.clock = clock;
    }

    /**
     * @param builder bound to the API, with nothing else to add
     * @param poll    how often a pause asks whether the call was given up
     */
    OpenAiClient(RestClient.Builder builder, JsonMapper json, Sleeper sleeper, Duration poll, Clock clock) {
        RestClient client = builder.build();
        this.http = new ProviderHttp(
                new OpenAiDialect(), HttpClients.always(client), json, new Pauses(sleeper, poll), clock);
        this.quick = http;
        this.quickTimeout = OpenAiProperties.QUICK;
        this.json = json;
        this.clock = clock;
    }

    @Override
    public ProviderKind provider() {
        return ProviderKind.OPENAI;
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
                        ProviderFailure.UNAVAILABLE, "OpenAI took too long to give the list of models");
            }
            return quick.getOnce(access, path);
        });
    }

    private List<OfferedModel> allPages(Function<String, JsonNode> ask) {
        List<OfferedModel> models = new ArrayList<>();
        String after = null;
        while (true) {
            String path = "/v1/models?limit=" + PAGE
                    + (after == null ? "" : "&after=" + URLEncoder.encode(after, StandardCharsets.UTF_8));
            JsonNode page = ask.apply(path);
            for (JsonNode model : page.path("data")) {
                OfferedModel offered = model(model);
                if (offered != null) {
                    models.add(offered);
                }
            }
            String last = string(page.path("last_id"));
            if (!page.path("has_more").asBoolean(false) || last == null) {
                return List.copyOf(models);
            }
            if (last.equals(after)) {
                throw new ProviderException(
                        ProviderFailure.UNAVAILABLE, "OpenAI gave the same page of models twice: " + last);
            }
            after = last;
        }
    }

    /** OpenAI names no efforts and no abilities of a model; the table of the server knows those of the usual ones. */
    private @Nullable OfferedModel model(JsonNode model) {
        String id = string(model.path("id"));
        if (id == null || !GENERAL.matcher(id).matches() || VARIANT.matcher(id).find()) {
            return null;
        }
        LocalDate shutdown = date(string(model.path("shutdown_date")));
        if (shutdown != null && !shutdown.isAfter(LocalDate.now(clock))) {
            return null;
        }
        long created = model.path("created").asLong(0);
        return new OfferedModel(
                id,
                id,
                null,
                shutdown == null ? ModelLifecycle.ACTIVE : ModelLifecycle.DEPRECATED,
                created > 0 ? Instant.ofEpochSecond(created) : null,
                null,
                List.of());
    }

    @Override
    public ProviderReply send(ProviderAccess access, ProviderRequest request) {
        boolean breakpoints = BREAKPOINTS.matcher(request.model()).matches();
        OpenAiConversation conversation = new OpenAiConversation(request, breakpoints, json);
        Duration timeout = request.timeout();
        Patience patience = new Patience(
                request.cancel(), timeout == null ? null : clock.instant().plus(timeout));
        while (true) {
            JsonNode reply = http.post(access, "/v1/responses", body(request, conversation, breakpoints), patience);
            Optional<ProviderReply> last = conversation.answered(reply);
            if (last.isPresent()) {
                return last.get();
            }
        }
    }

    private ObjectNode body(ProviderRequest request, OpenAiConversation conversation, boolean breakpoints) {
        ObjectNode body = json.createObjectNode();
        body.put("model", request.model())
                .put("store", false)
                .put("max_output_tokens", conversation.maxTokens())
                .put("parallel_tool_calls", false);
        ArrayNode include = body.putArray("include").add("reasoning.encrypted_content");
        if (request.webSearches() != null) {
            include.add("web_search_call.action.sources");
        }
        Effort effort = request.effort();
        if (effort != null) {
            body.putObject("reasoning").put("effort", effort.name().toLowerCase(Locale.ROOT));
        }
        if (breakpoints) {
            body.putObject("prompt_cache_options").put("mode", "explicit");
        }
        body.set("input", conversation.input());
        ReplyTool tool = request.tool();
        ArrayNode tools = body.putArray("tools");
        tools.addObject()
                .put("type", "function")
                .put("name", tool.name())
                .put("description", tool.description())
                .put("strict", true)
                .set("parameters", StrictSchema.of(tool.schema()));
        Integer searches = request.webSearches();
        if (searches != null) {
            tools.addObject().put("type", "web_search");
            body.put("max_tool_calls", searches);
        }
        if (conversation.forced()) {
            body.putObject("tool_choice").put("type", "function").put("name", tool.name());
        } else {
            body.put("tool_choice", "auto");
        }
        return body;
    }

    static @Nullable String string(JsonNode node) {
        return node.isString() ? node.stringValue() : null;
    }

    static String text(JsonNode node, String fallback) {
        return node.isString() ? node.stringValue() : fallback;
    }

    private static @Nullable LocalDate date(@Nullable String value) {
        if (value == null) {
            return null;
        }
        try {
            return LocalDate.parse(value);
        } catch (DateTimeParseException e) {
            return null;
        }
    }
}
