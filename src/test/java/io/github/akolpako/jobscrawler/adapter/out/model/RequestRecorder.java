package io.github.akolpako.jobscrawler.adapter.out.model;

import io.github.akolpako.jobscrawler.application.cv.CvGuides;
import io.github.akolpako.jobscrawler.application.evaluation.EvaluationGuides;
import io.github.akolpako.jobscrawler.application.port.in.evaluation.GuidePart;
import io.github.akolpako.jobscrawler.application.port.out.cv.CvAdviceModel;
import io.github.akolpako.jobscrawler.application.port.out.evaluation.EvaluationModel;
import io.github.akolpako.jobscrawler.domain.model.ModelTable;
import io.github.akolpako.jobscrawler.domain.model.OfferedModel;
import io.github.akolpako.jobscrawler.domain.model.ProviderAccess;
import io.github.akolpako.jobscrawler.domain.model.ProviderKind;
import io.github.akolpako.jobscrawler.domain.model.TokenUsage;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.Function;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import tools.jackson.databind.DeserializationFeature;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;
import tools.jackson.databind.node.ArrayNode;
import tools.jackson.databind.node.ObjectNode;

/**
 * The model of the server over a provider that answers every task in shape and keeps each request as one line: the
 * tool, the model, its effort, how the tool is asked for, the limit of tokens, the web searches, the system blocks, a guide by its
 * parts and another block by its first words, {@code *} after a cached one, and how many items the message has. It rejects the vacancies whose role contains
 * {@value #REJECTED_ROLE} and rates the rest green.
 */
public final class RequestRecorder {

    public static final String REJECTED_ROLE = "Trainee";
    public static final TokenUsage USAGE = new TokenUsage(1_200, 300, 900, 0, 0);

    private static final JsonMapper JSON = JsonMapper.builder()
            .disable(DeserializationFeature.FAIL_ON_TRAILING_TOKENS)
            .build();
    private static final int WORDS_OF_A_BLOCK = 4;
    private static final List<String> ITEMS = List.of("vacancies", "claims", "cards");

    private final List<String> requests = new CopyOnWriteArrayList<>();
    private final ProviderClients clients = new ProviderClients(List.of(new Client()));
    private final EvaluationModel evaluation = new ModelEvaluation(clients, JSON);
    private final CvAdviceModel cvAdvice = new ModelCvAdvice(clients, JSON);

    /** The table of models the server ships. */
    public static ModelTable shippedTable() {
        return new ModelTableResources(JSON).table(ProviderKind.ANTHROPIC).orElseThrow();
    }

    public EvaluationModel evaluation() {
        return evaluation;
    }

    public CvAdviceModel cvAdvice() {
        return cvAdvice;
    }

    /** The different requests so far with how often each was sent, in the order of the first one. */
    public String requests() {
        Map<String, Long> times = requests.stream()
                .collect(Collectors.groupingBy(Function.identity(), LinkedHashMap::new, Collectors.counting()));
        return times.entrySet().stream()
                .map(entry -> entry.getValue() + " x " + entry.getKey() + "\n")
                .collect(Collectors.joining());
    }

    private static String line(ProviderRequest request) {
        String blocks = request.system().stream()
                .map(block -> nameOf(block.text()) + (block.cached() ? "*" : ""))
                .collect(Collectors.joining(" | "));
        Integer searches = request.webSearches();
        return "%s %s %s %s %d%s [%s]%s"
                .formatted(
                        request.tool().name(),
                        request.model(),
                        request.effort() == null
                                ? "default"
                                : request.effort().name().toLowerCase(Locale.ROOT),
                        request.tool().forced() ? "forced" : "asked",
                        request.maxTokens(),
                        searches == null ? "" : " searches " + searches,
                        blocks,
                        items(request));
    }

    private static String nameOf(String text) {
        String parts = Stream.concat(
                        Stream.of("CV_REVIEW", "CV_FIT"),
                        Arrays.stream(GuidePart.values()).map(Enum::name))
                .filter(part -> text.contains(guide(part)))
                .collect(Collectors.joining("+"));
        return parts.isEmpty() ? firstWords(text) : "guide " + parts;
    }

    private static String guide(String part) {
        return switch (part) {
            case "CV_REVIEW" -> new CvGuides().review();
            case "CV_FIT" -> new CvGuides().fit();
            default -> new EvaluationGuides().part(GuidePart.valueOf(part));
        };
    }

    private static String firstWords(String text) {
        List<String> words = List.of(text.strip().split("\\s+"));
        return String.join(" ", words.subList(0, Math.min(WORDS_OF_A_BLOCK, words.size())));
    }

    private static String items(ProviderRequest request) {
        JsonNode asked = asked(request);
        return ITEMS.stream()
                .filter(asked::has)
                .map(field -> " " + field + " " + asked.path(field).size())
                .collect(Collectors.joining());
    }

    private static JsonNode asked(ProviderRequest request) {
        String message = request.turns().getFirst().text();
        int start = message.indexOf('{');
        return start < 0 ? JSON.createObjectNode() : JSON.readTree(message.substring(start));
    }

    private static JsonNode answer(ProviderRequest request) {
        return switch (request.tool().name()) {
            case ModelEvaluation.SUBMIT_FILTER -> verdicts(asked(request).path("vacancies"), "pass");
            case ModelEvaluation.SUBMIT_CARD_CHECK -> verdicts(asked(request).path("cards"), "download");
            case ModelEvaluation.SUBMIT_FILTER_CHECK -> checks(asked(request));
            case ModelEvaluation.SUBMIT_RATING -> ratings(asked(request));
            case ModelEvaluation.SAVE_BRIEF -> JSON.readTree("{\"text\": \"A software company.\"}");
            case ModelEvaluation.SAVE_TRANSLATION ->
                JSON.readTree(
                        "{\"sourceLanguage\": \"de\", \"text\": \"We build payment systems for shops and banks in the whole country.\"}");
            case ModelCvAdvice.SUBMIT_CV_REVIEW -> JSON.readTree("{\"recommendations\": []}");
            case ModelCvAdvice.SUBMIT_CV_FIT -> JSON.readTree("{\"keywords\": [], \"recommendations\": []}");
            default ->
                throw new IllegalStateException(
                        "no answer for " + request.tool().name());
        };
    }

    private static ObjectNode verdicts(JsonNode items, String accepted) {
        ObjectNode answer = JSON.createObjectNode();
        ArrayNode verdicts = answer.putArray("verdicts");
        for (JsonNode item : items) {
            String role = item.path("role").asString();
            boolean rejected = role.contains(REJECTED_ROLE);
            ObjectNode verdict = verdicts.addObject()
                    .put("vacancyId", item.path("id").asString())
                    .put("role", role)
                    .put("verdict", rejected ? "reject" : accepted);
            ArrayNode rules = verdict.putArray("rules");
            if (rejected) {
                rules.addObject()
                        .put("criterion", "language")
                        .put("quote", "German is a plus")
                        .put("found", "German");
            }
            verdict.putArray("marks");
        }
        answer.putArray("places");
        return answer;
    }

    private static ObjectNode checks(JsonNode asked) {
        ObjectNode answer = JSON.createObjectNode();
        ArrayNode claims = answer.putArray("claims");
        for (JsonNode claim : asked.path("claims")) {
            claims.addObject()
                    .put("claim", claim.path("claim").asString())
                    .put("states", "German is a plus")
                    .put("failCase", claim.path("rule").path("fail").asString())
                    .put("breaks", "yes");
        }
        return answer;
    }

    private static ObjectNode ratings(JsonNode asked) {
        ObjectNode answer = JSON.createObjectNode();
        ArrayNode ratings = answer.putArray("ratings");
        for (JsonNode vacancy : asked.path("vacancies")) {
            ObjectNode rating = ratings.addObject()
                    .put("vacancyId", vacancy.path("id").asString())
                    .put("verdict", "rate")
                    .put("summary", "A senior role in a team that builds payment systems.");
            rating.putArray("plus").add(1).add(2).add(3);
            rating.putArray("minus");
            rating.putArray("minusQuotes");
        }
        return answer;
    }

    private final class Client implements ProviderClient {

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
            requests.add(line(request));
            return new ProviderReply(answer(request), "", "tool_use", USAGE, "{}");
        }
    }
}
