package io.github.akolpako.jobscrawler.application.evaluation;

import io.github.akolpako.jobscrawler.adapter.out.model.ProviderCapabilities;
import io.github.akolpako.jobscrawler.adapter.out.model.ProviderClient;
import io.github.akolpako.jobscrawler.adapter.out.model.ProviderReply;
import io.github.akolpako.jobscrawler.adapter.out.model.ProviderRequest;
import io.github.akolpako.jobscrawler.application.port.out.model.ProviderException;
import io.github.akolpako.jobscrawler.application.port.out.model.ProviderFailure;
import io.github.akolpako.jobscrawler.domain.model.OfferedModel;
import io.github.akolpako.jobscrawler.domain.model.ProviderAccess;
import io.github.akolpako.jobscrawler.domain.model.ProviderKind;
import io.github.akolpako.jobscrawler.domain.model.TokenUsage;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;
import tools.jackson.databind.node.ArrayNode;
import tools.jackson.databind.node.ObjectNode;

/**
 * A provider that rejects by the rule {@code employment} every vacancy whose text has one of the phrases, passes the
 * rest, and gives the same answer to every claim of the check. Each call costs a million input tokens.
 */
final class ScriptedProvider implements ProviderClient {

    private static final JsonMapper JSON = JsonMapper.builder().build();
    private static final TokenUsage USAGE = new TokenUsage(1_000_000, 0, 0, 0, 0);

    final List<String> messages = new CopyOnWriteArrayList<>();
    private final List<String> rejected;
    private final String breaks;
    private String quoteEnd = "";
    private boolean down;
    private boolean checkSilent;

    ScriptedProvider(String breaks, String... rejected) {
        this.breaks = breaks;
        this.rejected = List.of(rejected);
    }

    static ScriptedProvider down() {
        ScriptedProvider provider = new ScriptedProvider("yes");
        provider.down = true;
        return provider;
    }

    /** Ends every quote with words the vacancy does not have. */
    ScriptedProvider misquoting() {
        quoteEnd = " in other words";
        return this;
    }

    /** Leaves every claim of the check without an answer. */
    ScriptedProvider withSilentCheck() {
        checkSilent = true;
        return this;
    }

    @Override
    public ProviderKind provider() {
        return ProviderKind.ANTHROPIC;
    }

    @Override
    public ProviderCapabilities capabilities() {
        return new ProviderCapabilities(true, true, 30_000);
    }

    @Override
    public List<OfferedModel> models(ProviderAccess access) {
        return List.of();
    }

    @Override
    public List<OfferedModel> modelsQuickly(ProviderAccess access) {
        return List.of();
    }

    @Override
    public ProviderReply send(ProviderAccess access, ProviderRequest request) {
        if (down) {
            throw new ProviderException(ProviderFailure.UNAVAILABLE, "down");
        }
        String message = request.turns().getFirst().text();
        messages.add(message);
        JsonNode asked = JSON.readTree(message.substring(message.indexOf('{')));
        ObjectNode answer = request.tool().name().equals("submit_filter") ? verdicts(asked) : checks(asked);
        return new ProviderReply(answer, "", "tool_use", USAGE, "{}");
    }

    private ObjectNode verdicts(JsonNode asked) {
        ObjectNode answer = JSON.createObjectNode();
        ArrayNode verdicts = answer.putArray("verdicts");
        for (JsonNode vacancy : asked.path("vacancies")) {
            ObjectNode verdict = verdicts.addObject();
            verdict.put("vacancyId", vacancy.path("id").asString());
            verdict.put("role", vacancy.path("role").asString());
            List<String> found = rejected.stream()
                    .filter(phrase -> vacancy.path("text").asString().contains(phrase))
                    .toList();
            verdict.put("verdict", found.isEmpty() ? "pass" : "reject");
            ArrayNode rules = verdict.putArray("rules");
            found.forEach(phrase -> rules.addObject()
                    .put("criterion", "employment")
                    .put("quote", phrase + quoteEnd)
                    .put("found", "not permanent"));
            verdict.putArray("marks");
        }
        answer.putArray("places");
        return answer;
    }

    private ObjectNode checks(JsonNode asked) {
        ObjectNode answer = JSON.createObjectNode();
        ArrayNode claims = answer.putArray("claims");
        if (checkSilent) {
            return answer;
        }
        for (JsonNode claim : asked.path("claims")) {
            claims.addObject()
                    .put("claim", claim.path("claim").asString())
                    .put("states", "what the text states")
                    .put("failCase", claim.path("rule").path("fail").asString())
                    .put("breaks", breaks);
        }
        return answer;
    }
}
