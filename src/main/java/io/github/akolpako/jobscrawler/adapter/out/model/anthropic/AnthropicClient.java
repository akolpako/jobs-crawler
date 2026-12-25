package io.github.akolpako.jobscrawler.adapter.out.model.anthropic;

import io.github.akolpako.jobscrawler.adapter.out.model.ProviderCapabilities;
import io.github.akolpako.jobscrawler.adapter.out.model.ProviderClient;
import io.github.akolpako.jobscrawler.adapter.out.model.ProviderReply;
import io.github.akolpako.jobscrawler.adapter.out.model.ProviderRequest;
import io.github.akolpako.jobscrawler.adapter.out.model.ReplyTool;
import io.github.akolpako.jobscrawler.adapter.out.model.SystemBlock;
import io.github.akolpako.jobscrawler.application.port.out.model.ProviderException;
import io.github.akolpako.jobscrawler.application.port.out.model.ProviderFailure;
import io.github.akolpako.jobscrawler.application.shared.Sleeper;
import io.github.akolpako.jobscrawler.domain.model.ApiKey;
import io.github.akolpako.jobscrawler.domain.model.Effort;
import io.github.akolpako.jobscrawler.domain.model.ModelLifecycle;
import io.github.akolpako.jobscrawler.domain.model.OfferedModel;
import io.github.akolpako.jobscrawler.domain.model.ProviderKind;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.function.Function;
import org.jspecify.annotations.Nullable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.http.client.ClientHttpRequestFactoryBuilder;
import org.springframework.boot.http.client.HttpClientSettings;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;
import tools.jackson.databind.node.ArrayNode;
import tools.jackson.databind.node.ObjectNode;

/**
 * The Messages API of Anthropic. Its own {@link RestClient}, cloned from the shared builder with longer timeouts and
 * without any interceptor that could log a request: the key travels in a header.
 */
@Component
@EnableConfigurationProperties(AnthropicProperties.class)
public class AnthropicClient implements ProviderClient {

    static final int MAX_BATCH_TEXT = 30_000;
    static final String WEB_SEARCH = "web_search_20250305";

    /** How often a pause before another attempt asks whether the run gave the call up. */
    static final Duration POLL = Duration.ofSeconds(1);

    private static final int PAGE = 1000;

    private final AnthropicHttp http;
    private final AnthropicHttp quick;
    private final Duration quickTimeout;
    private final JsonMapper json;
    private final Clock clock;

    @Autowired
    public AnthropicClient(
            RestClient.Builder builder,
            HttpClientSettings settings,
            AnthropicProperties properties,
            JsonMapper json,
            Clock clock) {
        this.http = new AnthropicHttp(
                clients(left -> restClient(builder, settings, properties, left), properties.read()),
                json,
                Thread::sleep,
                POLL,
                clock);
        this.quick = new AnthropicHttp(
                clients(left -> restClient(builder, settings, properties, left), properties.quick()),
                json,
                Thread::sleep,
                POLL,
                clock);
        this.quickTimeout = properties.quick();
        this.json = json;
        this.clock = clock;
    }

    /**
     * @param builder bound to the API, with nothing else to add
     * @param poll    how often a pause asks whether the call was given up
     */
    AnthropicClient(RestClient.Builder builder, JsonMapper json, Sleeper sleeper, Duration poll, Clock clock) {
        RestClient client = builder.build();
        this.http = new AnthropicHttp(new AnthropicHttp.Clients(client, _ -> client), json, sleeper, poll, clock);
        this.quick = http;
        this.quickTimeout = AnthropicProperties.QUICK;
        this.json = json;
        this.clock = clock;
    }

    private static AnthropicHttp.Clients clients(Function<Duration, RestClient> withRead, Duration read) {
        return new AnthropicHttp.Clients(
                withRead.apply(read), left -> withRead.apply(left.compareTo(read) < 0 ? left : read));
    }

    private static RestClient restClient(
            RestClient.Builder builder, HttpClientSettings settings, AnthropicProperties properties, Duration read) {
        return builder.clone()
                .requestFactory(
                        ClientHttpRequestFactoryBuilder.jdk().build(settings.withTimeouts(properties.connect(), read)))
                .baseUrl(properties.address().toString())
                .build();
    }

    @Override
    public ProviderKind provider() {
        return ProviderKind.ANTHROPIC;
    }

    @Override
    public ProviderCapabilities capabilities() {
        return new ProviderCapabilities(true, true, MAX_BATCH_TEXT);
    }

    @Override
    public List<OfferedModel> models(ApiKey key) {
        return allPages(path -> http.get(key, path));
    }

    // Every page has the timeout to itself, and none is asked once the whole list has taken that long.
    @Override
    public List<OfferedModel> modelsQuickly(ApiKey key) {
        Instant deadline = clock.instant().plus(quickTimeout);
        return allPages(path -> {
            if (!clock.instant().isBefore(deadline)) {
                throw new ProviderException(
                        ProviderFailure.UNAVAILABLE, "Anthropic took too long to give the list of models");
            }
            return quick.getOnce(key, path);
        });
    }

    private static List<OfferedModel> allPages(Function<String, JsonNode> ask) {
        List<OfferedModel> models = new ArrayList<>();
        String after = null;
        while (true) {
            String path = "/v1/models?limit=" + PAGE
                    + (after == null ? "" : "&after_id=" + URLEncoder.encode(after, StandardCharsets.UTF_8));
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
                        ProviderFailure.UNAVAILABLE, "Anthropic gave the same page of models twice: " + last);
            }
            after = last;
        }
    }

    private static @Nullable OfferedModel model(JsonNode model) {
        String id = string(model.path("id"));
        String lifecycle = string(model.path("lifecycle"));
        if (id == null || "retired".equals(lifecycle)) {
            return null;
        }
        String name = string(model.path("display_name"));
        JsonNode search = model.path("capabilities")
                .path("server_tools")
                .path("web_search")
                .path("supported");
        return new OfferedModel(
                id,
                name == null ? id : name,
                string(model.path("line")),
                "deprecated".equals(lifecycle) ? ModelLifecycle.DEPRECATED : ModelLifecycle.ACTIVE,
                instant(string(model.path("created_at"))),
                search.isBoolean() ? search.booleanValue() : null,
                efforts(model.path("capabilities").path("effort")));
    }

    /** The levels the provider says the model takes; a level it adds later is left out. */
    private static List<Effort> efforts(JsonNode levels) {
        return Arrays.stream(Effort.values())
                .filter(effort -> levels.path(effort.name().toLowerCase(Locale.ROOT))
                        .path("supported")
                        .asBoolean(false))
                .toList();
    }

    @Override
    public ProviderReply send(ApiKey key, ProviderRequest request) {
        AnthropicConversation conversation = new AnthropicConversation(request, json);
        Duration timeout = request.timeout();
        AnthropicHttp.Patience patience = new AnthropicHttp.Patience(
                request.cancel(), timeout == null ? null : clock.instant().plus(timeout));
        while (true) {
            JsonNode reply = http.post(
                    key, "/v1/messages", body(request, conversation.messages(), conversation.maxTokens()), patience);
            Optional<ProviderReply> last = conversation.answered(reply);
            if (last.isPresent()) {
                return last.get();
            }
        }
    }

    private ObjectNode body(ProviderRequest request, ArrayNode messages, int maxTokens) {
        ObjectNode body = json.createObjectNode();
        body.put("model", request.model()).put("max_tokens", maxTokens);
        Effort effort = request.effort();
        if (effort != null) {
            body.putObject("output_config").put("effort", effort.name().toLowerCase(Locale.ROOT));
        }
        if (!request.system().isEmpty()) {
            ArrayNode system = body.putArray("system");
            for (SystemBlock block : request.system()) {
                ObjectNode node = system.addObject().put("type", "text").put("text", block.text());
                if (block.cached()) {
                    node.putObject("cache_control").put("type", "ephemeral");
                }
            }
        }
        body.set("messages", messages);
        ReplyTool tool = request.tool();
        ArrayNode tools = body.putArray("tools");
        tools.addObject()
                .put("name", tool.name())
                .put("description", tool.description())
                .put("strict", true)
                .set("input_schema", tool.schema());
        Integer searches = request.webSearches();
        if (searches != null) {
            tools.addObject().put("type", WEB_SEARCH).put("name", "web_search").put("max_uses", searches);
        }
        ObjectNode choice = body.putObject("tool_choice");
        if (tool.forced()) {
            choice.put("type", "tool").put("name", tool.name());
        } else {
            choice.put("type", "auto");
        }
        return body;
    }

    static @Nullable String string(JsonNode node) {
        return node.isString() ? node.stringValue() : null;
    }

    private static @Nullable Instant instant(@Nullable String value) {
        if (value == null) {
            return null;
        }
        try {
            return Instant.parse(value);
        } catch (DateTimeParseException e) {
            return null;
        }
    }
}
