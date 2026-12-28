package io.github.akolpako.jobscrawler.application.evaluation;

import io.github.akolpako.jobscrawler.adapter.out.model.ProviderCapabilities;
import io.github.akolpako.jobscrawler.adapter.out.model.ProviderClient;
import io.github.akolpako.jobscrawler.adapter.out.model.ProviderReply;
import io.github.akolpako.jobscrawler.adapter.out.model.ProviderRequest;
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
 * A provider that rejects every vacancy whose text has the phrase by one rule and rates the rest. Each call costs a
 * million input tokens.
 */
final class ScriptedRatings implements ProviderClient {

    private static final JsonMapper JSON = JsonMapper.builder().build();
    private static final TokenUsage USAGE = new TokenUsage(1_000_000, 0, 0, 0, 0);

    final List<String> models = new CopyOnWriteArrayList<>();
    private final String rule;
    private final String phrase;
    private final int bareAnswers;
    private final ProviderKind provider;

    private ScriptedRatings(String rule, String phrase, int bareAnswers, ProviderKind provider) {
        this.rule = rule;
        this.phrase = phrase;
        this.bareAnswers = bareAnswers;
        this.provider = provider;
    }

    static ScriptedRatings rejecting(String rule, String phrase) {
        return new ScriptedRatings(rule, phrase, 0, ProviderKind.ANTHROPIC);
    }

    /** Leaves the rule and the quote out of the rejection in this many answers, as the first ones. */
    ScriptedRatings withBareAnswers(int answers) {
        return new ScriptedRatings(rule, phrase, answers, provider);
    }

    ScriptedRatings asOpenAi() {
        return new ScriptedRatings(rule, phrase, bareAnswers, ProviderKind.OPENAI);
    }

    ScriptedRatings asGemini() {
        return new ScriptedRatings(rule, phrase, bareAnswers, ProviderKind.GEMINI);
    }

    @Override
    public ProviderKind provider() {
        return provider;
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
        models.add(request.model());
        String message = request.turns().getFirst().text();
        boolean bare = models.size() <= bareAnswers;
        ObjectNode answer = JSON.createObjectNode();
        ArrayNode ratings = answer.putArray("ratings");
        for (JsonNode vacancy :
                JSON.readTree(message.substring(message.indexOf('{'))).path("vacancies")) {
            rate(ratings.addObject(), vacancy, bare);
        }
        return new ProviderReply(answer, "", "tool_use", USAGE, "{}");
    }

    private void rate(ObjectNode rating, JsonNode vacancy, boolean bare) {
        boolean rejected = vacancy.path("text").asString().contains(phrase);
        rating.put("vacancyId", vacancy.path("id").asString());
        rating.put("verdict", rejected ? "reject" : "rate");
        rating.putArray("plus");
        rating.putArray("minus");
        rating.put("summary", rejected ? "" : "Backend work on a product");
        rating.putArray("minusQuotes");
        if (rejected && !bare) {
            rating.putObject("reject").put("criterion", rule).put("quote", phrase);
        }
    }
}
