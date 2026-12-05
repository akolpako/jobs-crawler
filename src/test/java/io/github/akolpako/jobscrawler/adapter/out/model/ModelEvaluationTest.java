package io.github.akolpako.jobscrawler.adapter.out.model;

import static org.assertj.core.api.Assertions.assertThat;

import io.github.akolpako.jobscrawler.application.port.in.evaluation.Batch;
import io.github.akolpako.jobscrawler.application.port.in.evaluation.EvaluationStage;
import io.github.akolpako.jobscrawler.application.port.in.evaluation.FilterSubmission;
import io.github.akolpako.jobscrawler.application.port.in.place.PlaceAnswer;
import io.github.akolpako.jobscrawler.application.port.in.place.SpellingAnswer;
import io.github.akolpako.jobscrawler.application.port.in.place.SpellingBatch;
import io.github.akolpako.jobscrawler.application.port.in.place.SpellingTask;
import io.github.akolpako.jobscrawler.application.port.out.evaluation.FilterCall;
import io.github.akolpako.jobscrawler.application.port.out.evaluation.FilterReply;
import io.github.akolpako.jobscrawler.application.port.out.evaluation.ModelCorrection;
import io.github.akolpako.jobscrawler.application.port.out.evaluation.ModelTarget;
import io.github.akolpako.jobscrawler.domain.evaluation.Criteria;
import io.github.akolpako.jobscrawler.domain.evaluation.FilterResult.Verdict;
import io.github.akolpako.jobscrawler.domain.evaluation.FilterVerdict;
import io.github.akolpako.jobscrawler.domain.evaluation.RuleBreach;
import io.github.akolpako.jobscrawler.domain.fixture.Journey;
import io.github.akolpako.jobscrawler.domain.fixture.ModelKeyFixture;
import io.github.akolpako.jobscrawler.domain.fixture.ModelTableFixture;
import io.github.akolpako.jobscrawler.domain.fixture.PlaceAliasFixture;
import io.github.akolpako.jobscrawler.domain.fixture.PlaceFixture;
import io.github.akolpako.jobscrawler.domain.fixture.VacancyFixture;
import io.github.akolpako.jobscrawler.domain.model.ApiKey;
import io.github.akolpako.jobscrawler.domain.model.OfferedModel;
import io.github.akolpako.jobscrawler.domain.model.ProviderKind;
import io.github.akolpako.jobscrawler.domain.model.TokenUsage;
import io.github.akolpako.jobscrawler.domain.place.PlaceKind;
import io.github.akolpako.jobscrawler.domain.place.PlaceStep;
import io.github.akolpako.jobscrawler.domain.shared.MainLanguage;
import io.github.akolpako.jobscrawler.domain.vacancy.Vacancy;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.Stream;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

class ModelEvaluationTest {

    private static final JsonMapper JSON = JsonMapper.builder().build();
    private static final TokenUsage USAGE = new TokenUsage(1_200, 300, 900, 0, 0);
    private static final String GUIDE = "Judge the hard rules.";
    private static final ApiKey KEY = ModelKeyFixture.create().build().key();
    private static final Vacancy VACANCY =
            VacancyFixture.create().withId("v1").fetched().build();
    private static final Vacancy EXAMPLE =
            VacancyFixture.create().withId("v2").withCity("Bern BE").fetched().build();
    private static final Batch BATCH = new Batch(
            "b1",
            EvaluationStage.FILTER,
            Instant.parse("2026-12-05T10:30:00Z"),
            Journey.CRITERIA,
            List.of(VACANCY),
            List.of(),
            new SpellingBatch(
                    List.of(new SpellingTask(
                            PlaceAliasFixture.create().withRaw("Bern BE").build(), 3, EXAMPLE)),
                    List.of(PlaceFixture.city().build())));
    private static final String REJECTION = """
            {"verdicts": [{"vacancyId": "v1", "role": "Senior Software Engineer", "verdict": "reject",
              "rules": [{"criterion": "level", "quote": "Junior role"}], "marks": ["office"], "other": "Agency post"}],
             "places": [{"key": "bern", "paths": [[{"id": "place-zug"}, {"kind": "district", "name": "Altstadt"}]]},
                        {"key": "remote", "remote": true}]}""";

    private final RecordingClient client = new RecordingClient();
    private final ModelEvaluation evaluation = new ModelEvaluation(new ProviderClients(List.of(client)), JSON);

    private static FilterCall call(boolean forced, List<ModelCorrection> corrections) {
        return new FilterCall(
                new ModelTarget(ProviderKind.ANTHROPIC, KEY, ModelTableFixture.HAIKU, forced),
                GUIDE,
                MainLanguage.DE,
                BATCH,
                corrections);
    }

    private FilterReply answering(@Nullable String toolInput) {
        client.answers(toolInput == null ? null : JSON.readTree(toolInput));
        return evaluation.filter(call(true, List.of()));
    }

    private static JsonNode jsonAfterFirstLine(String text) {
        return JSON.readTree(text.substring(text.indexOf('\n') + 1));
    }

    @Nested
    class Request {

        @Test
        void filter_sendsGuideThenCachedCriteria() {
            evaluation.filter(call(true, List.of()));

            ProviderRequest request = client.request();
            assertThat(request.system()).extracting(SystemBlock::cached).containsExactly(false, true);
            assertThat(request.system().getFirst().text()).isEqualTo(GUIDE);
            assertThat(request.system().get(1).text())
                    .contains("\"key\":\"level\"")
                    .endsWith("The user's main language: de. Write your own texts in it; quotes stay in the "
                            + "language of the text.");
        }

        @Test
        void filter_sendsBatchInFieldsOfNextBatch() {
            evaluation.filter(call(true, List.of()));

            assertThat(client.request().turns()).singleElement().satisfies(turn -> {
                assertThat(turn.role()).isEqualTo(ProviderTurn.Role.USER);
                assertThat(jsonAfterFirstLine(turn.text())).isEqualTo(JSON.readTree("""
                        {"vacancies": [{"id": "v1", "company": "Example AG", "role": "Senior Software Engineer",
                           "city": "Bern", "postedAt": "2026-11-13",
                           "attrs": {"salaryFrom": null, "salaryTo": null, "language": null, "workplace": null,
                             "employmentType": null},
                           "text": "We build payment systems in Java and Spring. German is a plus."}],
                         "places": [{"key": "bern be", "raw": "Bern BE", "vacancies": 3,
                           "example": {"id": "v2", "role": "Senior Software Engineer", "company": "Example AG",
                             "source": "jobsch", "city": "Bern BE"}}],
                         "knownPlaces": [{"id": "place-zug", "kind": "city", "name": "Zug", "code": null,
                           "parentId": "place-ch-zg"}]}"""));
            });
        }

        @Test
        void filter_asksForStrictToolOfAnswer() {
            evaluation.filter(call(false, List.of()));

            ProviderRequest request = client.request();
            assertThat(request.model()).isEqualTo(ModelTableFixture.HAIKU);
            assertThat(request.tool().name()).isEqualTo("submit_filter");
            assertThat(request.tool().forced()).isFalse();
            assertThat(request.tool().schema()).isEqualTo(Schemas.read("submit_filter"));
            assertThat(request.webSearches()).isNull();
            assertThat(request.maxTokens()).isEqualTo(4_000);
        }

        @Test
        void filter_corrections_followBatchAsAnswerAndProblem() {
            evaluation.filter(call(true, List.of(new ModelCorrection("{\"verdicts\":[]}", "missing: [v1]"))));

            List<ProviderTurn> turns = client.request().turns();
            assertThat(turns)
                    .extracting(ProviderTurn::role)
                    .containsExactly(ProviderTurn.Role.USER, ProviderTurn.Role.ASSISTANT, ProviderTurn.Role.USER);
            assertThat(turns.get(1).text()).isEqualTo("{\"verdicts\":[]}");
            assertThat(turns.get(2).text())
                    .isEqualTo("The server did not take this answer: missing: [v1]\n"
                            + "Call the tool again with the whole answer corrected.");
        }

        @Test
        void filter_emptyEarlierAnswer_goesBackAsPlaceholder() {
            evaluation.filter(call(true, List.of(new ModelCorrection("", "no tool call"))));

            assertThat(client.request().turns().get(1).text()).isEqualTo("(no answer)");
        }
    }

    @Nested
    class Reply {

        @Test
        void filter_toolInput_readsVerdictsAndPlaces() {
            FilterReply reply = answering(REJECTION);

            assertThat(reply).isInstanceOfSatisfying(FilterReply.Answered.class, answered -> {
                assertThat(answered.verdicts())
                        .containsExactly(new FilterSubmission(
                                "v1",
                                "Senior Software Engineer",
                                new FilterVerdict(
                                        Verdict.REJECT,
                                        List.of(new RuleBreach("level", "Junior role")),
                                        List.of(Criteria.Mark.of("office"), Criteria.Mark.other("Agency post")))));
                assertThat(answered.places())
                        .containsExactly(
                                new SpellingAnswer(
                                        "bern",
                                        new PlaceAnswer.Located(List.of(List.of(
                                                PlaceStep.known("place-zug"),
                                                new PlaceStep(null, PlaceKind.DISTRICT, null, "Altstadt"))))),
                                new SpellingAnswer("remote", new PlaceAnswer.Remote()));
                assertThat(answered.usage()).isEqualTo(USAGE);
                assertThat(JSON.readTree(answered.answer())).isEqualTo(JSON.readTree(REJECTION));
            });
        }

        @Test
        void filter_noToolCall_isMalformedWithText() {
            FilterReply reply = answering(null);

            assertThat(reply)
                    .isEqualTo(new FilterReply.Malformed(
                            "You ended your turn (end_turn) without calling the tool submit_filter",
                            USAGE,
                            "I think they all pass."));
        }

        @ParameterizedTest
        @MethodSource("malformed")
        void filter_answerNotInShape_isMalformed(String input, String problem) {
            FilterReply reply = answering(input);

            assertThat(reply)
                    .isInstanceOfSatisfying(
                            FilterReply.Malformed.class,
                            malformed -> assertThat(malformed.problem()).startsWith(problem));
        }

        static Stream<Arguments> malformed() {
            return Stream.of(
                    Arguments.of(
                            "{\"verdicts\": \"all pass\", \"places\": []}",
                            "The answer does not follow the schema of submit_filter"),
                    Arguments.of(
                            "{\"verdicts\": [{\"vacancyId\": \"v1\", \"role\": \"R\", \"verdict\": \"maybe\"}]}",
                            "Vacancy v1: Unknown Verdict maybe"),
                    Arguments.of(
                            "{\"verdicts\": [{\"vacancyId\": \"v1\", \"role\": \"R\", \"verdict\": \"reject\"}]}",
                            "Vacancy v1: "),
                    Arguments.of(
                            "{\"verdicts\": [{\"role\": \"R\", \"verdict\": \"pass\"}]}",
                            "The field vacancyId is missing"),
                    Arguments.of(
                            "{\"verdicts\": [{\"vacancyId\": \"v1\", \"role\": \"R\", \"verdict\": \"reject\","
                                    + " \"rules\": [{\"criterion\": \" \", \"quote\": \"q\"}]}]}",
                            "Vacancy v1: The field criterion is blank"),
                    Arguments.of(
                            "{\"verdicts\": [], \"places\": [{\"key\": \"bern\", \"remote\": true, \"unsure\": true}]}",
                            "Place bern: give exactly one of paths, remote, unsure or ambiguous"),
                    Arguments.of(
                            "{\"verdicts\": [], \"places\": [{\"key\": \"bern\", \"paths\": [[{\"kind\": \"town\"}]]}]}",
                            "Unknown PlaceKind town"));
        }
    }

    private static final class RecordingClient implements ProviderClient {

        private final List<ProviderRequest> requests = new ArrayList<>();
        private @Nullable JsonNode input;

        void answers(@Nullable JsonNode toolInput) {
            this.input = toolInput;
        }

        ProviderRequest request() {
            return requests.getLast();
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
        public List<OfferedModel> models(ApiKey key) {
            return List.of();
        }

        @Override
        public ProviderReply send(ApiKey key, ProviderRequest request) {
            requests.add(request);
            JsonNode given = input;
            return given == null
                    ? new ProviderReply(null, "I think they all pass.", "end_turn", USAGE, "{}")
                    : new ProviderReply(given, "", "tool_use", USAGE, "{}");
        }
    }
}
