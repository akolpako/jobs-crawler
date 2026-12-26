package io.github.akolpako.jobscrawler.adapter.out.model;

import static org.assertj.core.api.Assertions.assertThat;

import io.github.akolpako.jobscrawler.application.port.in.company.BriefUpdate;
import io.github.akolpako.jobscrawler.application.port.in.evaluation.Batch;
import io.github.akolpako.jobscrawler.application.port.in.evaluation.EvaluationStage;
import io.github.akolpako.jobscrawler.application.port.in.evaluation.FilterSubmission;
import io.github.akolpako.jobscrawler.application.port.in.evaluation.RatingSubmission;
import io.github.akolpako.jobscrawler.application.port.in.place.PlaceAnswer;
import io.github.akolpako.jobscrawler.application.port.in.place.SpellingAnswer;
import io.github.akolpako.jobscrawler.application.port.in.place.SpellingBatch;
import io.github.akolpako.jobscrawler.application.port.in.place.SpellingTask;
import io.github.akolpako.jobscrawler.application.port.out.evaluation.BriefCall;
import io.github.akolpako.jobscrawler.application.port.out.evaluation.BriefReply;
import io.github.akolpako.jobscrawler.application.port.out.evaluation.ClaimAnswer;
import io.github.akolpako.jobscrawler.application.port.out.evaluation.FilterCall;
import io.github.akolpako.jobscrawler.application.port.out.evaluation.FilterReply;
import io.github.akolpako.jobscrawler.application.port.out.evaluation.InvalidPart;
import io.github.akolpako.jobscrawler.application.port.out.evaluation.ModelCorrection;
import io.github.akolpako.jobscrawler.application.port.out.evaluation.ModelTarget;
import io.github.akolpako.jobscrawler.application.port.out.evaluation.RatingCall;
import io.github.akolpako.jobscrawler.application.port.out.evaluation.RatingReply;
import io.github.akolpako.jobscrawler.application.port.out.evaluation.RejectionCheckCall;
import io.github.akolpako.jobscrawler.application.port.out.evaluation.RejectionCheckReply;
import io.github.akolpako.jobscrawler.application.port.out.evaluation.RejectionClaim;
import io.github.akolpako.jobscrawler.application.port.out.evaluation.TranslationCall;
import io.github.akolpako.jobscrawler.application.port.out.evaluation.TranslationReply;
import io.github.akolpako.jobscrawler.application.port.out.model.CallCancel;
import io.github.akolpako.jobscrawler.domain.company.Company;
import io.github.akolpako.jobscrawler.domain.evaluation.Criteria;
import io.github.akolpako.jobscrawler.domain.evaluation.CriteriaVersion;
import io.github.akolpako.jobscrawler.domain.evaluation.FilterResult.Verdict;
import io.github.akolpako.jobscrawler.domain.evaluation.FilterVerdict;
import io.github.akolpako.jobscrawler.domain.evaluation.Finding;
import io.github.akolpako.jobscrawler.domain.evaluation.MinusQuote;
import io.github.akolpako.jobscrawler.domain.evaluation.RatingRejection;
import io.github.akolpako.jobscrawler.domain.evaluation.RatingVerdict;
import io.github.akolpako.jobscrawler.domain.evaluation.RuleBreach;
import io.github.akolpako.jobscrawler.domain.fixture.CompanyFixture;
import io.github.akolpako.jobscrawler.domain.fixture.CriteriaFixture;
import io.github.akolpako.jobscrawler.domain.fixture.FilterResultFixture;
import io.github.akolpako.jobscrawler.domain.fixture.Journey;
import io.github.akolpako.jobscrawler.domain.fixture.ModelKeyFixture;
import io.github.akolpako.jobscrawler.domain.fixture.ModelTableFixture;
import io.github.akolpako.jobscrawler.domain.fixture.PlaceAliasFixture;
import io.github.akolpako.jobscrawler.domain.fixture.PlaceCandidateFixture;
import io.github.akolpako.jobscrawler.domain.fixture.PlaceFixture;
import io.github.akolpako.jobscrawler.domain.fixture.VacancyFixture;
import io.github.akolpako.jobscrawler.domain.model.Effort;
import io.github.akolpako.jobscrawler.domain.model.KnownModel;
import io.github.akolpako.jobscrawler.domain.model.ProviderAccess;
import io.github.akolpako.jobscrawler.domain.model.ProviderKind;
import io.github.akolpako.jobscrawler.domain.model.TokenUsage;
import io.github.akolpako.jobscrawler.domain.place.CityPlaces;
import io.github.akolpako.jobscrawler.domain.place.PlaceKind;
import io.github.akolpako.jobscrawler.domain.place.PlaceStep;
import io.github.akolpako.jobscrawler.domain.shared.MainLanguage;
import io.github.akolpako.jobscrawler.domain.vacancy.Vacancy;
import java.time.Instant;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.List;
import java.util.Map;
import java.util.stream.Stream;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.MethodSource;
import org.junit.jupiter.params.provider.ValueSource;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

class ModelEvaluationTest {

    private static final String WHAT_TO_SEND =
            "To reject the vacancy, send verdict \"reject\" with a complete reject: the key of the hard rule that fails"
                    + " as criterion and a quote copied from the vacancy, with plus and minus [] and an empty summary."
                    + " To rate it, send verdict \"rate\" with reject null, with plus, minus and a summary. The summary"
                    + " never tells a rejection";

    private static final JsonMapper JSON = JsonMapper.builder().build();
    private static final TokenUsage USAGE = RecordingClient.USAGE;
    private static final String GUIDE = "Judge the hard rules.";
    private static final ProviderAccess KEY = ModelKeyFixture.create().build().access();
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
                    List.of(
                            new SpellingTask(
                                    PlaceAliasFixture.create()
                                            .withRaw("Bern BE")
                                            .build(),
                                    3,
                                    EXAMPLE,
                                    List.of()),
                            new SpellingTask(
                                    PlaceAliasFixture.create().withRaw("Cham").build(),
                                    1,
                                    EXAMPLE,
                                    List.of(
                                            PlaceCandidateFixture.town()
                                                    .withName("Cham")
                                                    .withRegion("CH-ZG", "Zug")
                                                    .withPopulation(17000L)
                                                    .build(),
                                            PlaceCandidateFixture.region()
                                                    .stored("place-ch-ag")
                                                    .build()))),
                    List.of(PlaceFixture.city().build())),
            Map.of());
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
                    .endsWith("The user's language: German (de). Write your own texts in it, not in the language "
                            + "of a vacancy (attrs.language) or of a web page; quotes stay in the language of the "
                            + "text.");
        }

        @Test
        void filter_sendsBatchInFieldsOfNextBatch() {
            evaluation.filter(call(true, List.of()));

            assertThat(client.request().turns()).singleElement().satisfies(turn -> {
                assertThat(turn.role()).isEqualTo(ProviderTurn.Role.USER);
                assertThat(jsonAfterFirstLine(turn.text())).isEqualTo(JSON.readTree("""
                        {"vacancies": [{"id": "v1", "company": "Example AG", "role": "Senior Software Engineer",
                           "city": "Bern", "postedAt": "2026-11-13",
                           "attrs": {"salaryFrom": null, "salaryTo": null, "currency": null, "language": null, "workplace": null,
                             "employmentType": null},
                           "text": "We build payment systems in Java and Spring. German is a plus."}],
                         "places": [{"key": "bern be", "raw": "Bern BE", "vacancies": 3,
                           "example": {"role": "Senior Software Engineer", "company": "Example AG",
                             "source": "jobsch", "city": "Bern BE"}},
                           {"key": "cham", "raw": "Cham", "vacancies": 1,
                            "example": {"role": "Senior Software Engineer", "company": "Example AG",
                             "source": "jobsch", "city": "Bern BE"},
                            "candidates": [{"name": "Cham", "region": "Zug", "country": "CH", "population": 17000,
                                             "path": [{"kind": "country", "code": "CH"},
                                                      {"kind": "region", "code": "CH-ZG", "name": "Zug"},
                                                      {"kind": "city", "name": "Cham"}]},
                                            {"name": "Aargau", "country": "CH", "path": [{"id": "place-ch-ag"}]}]}],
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
            assertThat(Schemas.fieldsOf(request.tool().schema()))
                    .isEqualTo(Schemas.fieldsOf(Schemas.read("submit_filter")));
            assertThat(request.webSearches()).isNull();
            assertThat(request.maxTokens()).isEqualTo(4_000);
        }

        @Test
        void filter_offersAsKeysOfPlaces_onlyTheSpellingsOfTheBatch() {
            evaluation.filter(call(true, List.of()));

            assertThat(client.request()
                            .tool()
                            .schema()
                            .at("/properties/places/items/properties/key/enum")
                            .valueStream()
                            .map(JsonNode::asString))
                    .containsExactly("bern be", "cham");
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
        void filter_correctionOfPart_asksOnlyForIt() {
            evaluation.filter(call(
                    true,
                    List.of(new ModelCorrection("{}", "Vacancy v1: The field role is missing", "the vacancies [v1]"))));

            assertThat(client.request().turns().get(2).text())
                    .isEqualTo("The server did not take a part of the answer: Vacancy v1: The field role is missing\n"
                            + "Everything else is stored. Call the tool again with only the vacancies [v1], and leave"
                            + " out all the others; a list with nothing to correct is empty.");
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
        void filter_ruleWithFound_readsItIntoTheBreach() {
            FilterReply reply = answering("""
                    {"verdicts": [{"vacancyId": "v1", "role": "Senior Software Engineer", "verdict": "reject",
                      "rules": [{"criterion": "level", "quote": "Junior role", "found": "Junior level"}]}],
                     "places": []}""");

            assertThat(reply)
                    .isInstanceOfSatisfying(
                            FilterReply.Answered.class,
                            answered -> assertThat(answered.verdicts())
                                    .extracting(
                                            submission -> submission.verdict().rules())
                                    .containsExactly(
                                            List.of(FilterResultFixture.rule("level", "Junior role", "Junior level"))));
        }

        @Test
        void filter_noToolCall_isMalformedWithText() {
            FilterReply reply = answering(null);

            assertThat(reply)
                    .isEqualTo(new FilterReply.Malformed(
                            "You ended your turn (end_turn) without calling the tool submit_filter",
                            USAGE,
                            "I think they all pass.",
                            "end_turn"));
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
                            "{\"verdicts\": [], \"places\": 1}",
                            "The answer does not follow the schema of submit_filter"));
        }

        private static final String V2_PASSES = "{\"vacancyId\": \"v2\", \"role\": \"R\", \"verdict\": \"pass\"}";

        @ParameterizedTest
        @CsvSource(
                delimiter = ';',
                quoteCharacter = '`',
                value = {
                    "{\"key\": \"bern\", \"remote\": true, \"unsure\": true}; "
                            + "Place bern: give exactly one of paths, remote, unsure or ambiguous",
                    "{\"key\": \"bern\", \"paths\": [[{\"kind\": \"town\"}]]}; Place bern: Unknown PlaceKind town"
                })
        void filter_onePlaceNotInShape_keepsVerdictsAndNamesIt(String place, String problem) {
            FilterReply reply = answering("{\"verdicts\": [" + V2_PASSES + "], \"places\": [" + place + "]}");

            assertThat(reply).isInstanceOfSatisfying(FilterReply.Answered.class, answered -> {
                assertThat(answered.verdicts())
                        .extracting(FilterSubmission::vacancyId)
                        .containsExactly("v2");
                assertThat(answered.invalidPlaces()).containsExactly(new InvalidPart("bern", problem));
            });
        }

        @Test
        void filter_verdictWithoutVacancyId_keepsOthers() {
            FilterReply reply = answering(
                    "{\"verdicts\": [{\"role\": \"R\", \"verdict\": \"pass\"}, " + V2_PASSES + "], \"places\": []}");

            assertThat(reply).isInstanceOfSatisfying(FilterReply.Answered.class, answered -> {
                assertThat(answered.verdicts())
                        .extracting(FilterSubmission::vacancyId)
                        .containsExactly("v2");
                assertThat(answered.invalid()).isEmpty();
            });
        }

        @ParameterizedTest
        @CsvSource(
                delimiter = '|',
                value = {
                    "OT engineering, not Java | OT engineering, not Java",
                    "Payment settlement and clearing infrastructure | Payment settlement and clearing infrastructure",
                    "A role for somebody who runs the plants and only now and then writes code "
                            + "| A role for somebody who runs the plants and only now and…"
                })
        void filter_foundPastTheLimitAskedFor_isTaken(String found, String taken) {
            FilterReply reply = answering("""
                    {"verdicts": [{"vacancyId": "v1", "role": "R", "verdict": "reject",
                      "rules": [{"criterion": "level", "quote": "Junior role", "found": "%s"}]}],
                     "places": []}""".formatted(found));

            assertThat(reply).isInstanceOfSatisfying(FilterReply.Answered.class, answered -> {
                assertThat(answered.invalid()).isEmpty();
                assertThat(answered.verdicts())
                        .extracting(submission -> submission.verdict().rules())
                        .containsExactly(List.of(FilterResultFixture.rule("level", "Junior role", taken)));
            });
        }

        @Test
        void filter_markWithoutUnclearAndLongOther_dropsMarkAndKeepsOther() {
            FilterReply reply = answering("""
                    {"verdicts": [{"vacancyId": "v1", "role": "R", "verdict": "pass", "marks": ["level", "office", ""],
                      "other": "Start date and contract unclear"}], "places": []}""");

            assertThat(reply).isInstanceOfSatisfying(FilterReply.Answered.class, answered -> {
                assertThat(answered.invalid()).isEmpty();
                assertThat(answered.verdicts())
                        .extracting(submission -> submission.verdict().marks())
                        .containsExactly(List.of(
                                Criteria.Mark.of("office"),
                                new Criteria.Mark(Criteria.OTHER, "Start date and contract unclear")));
            });
        }

        @ParameterizedTest
        @MethodSource("invalidVerdict")
        void filter_oneVerdictNotInShape_keepsOthersAndNamesIt(String verdict, String problem) {
            FilterReply reply = answering("{\"verdicts\": [" + verdict
                    + ", {\"vacancyId\": \"v2\", \"role\": \"R\", \"verdict\": \"pass\"}], \"places\": []}");

            assertThat(reply).isInstanceOfSatisfying(FilterReply.Answered.class, answered -> {
                assertThat(answered.verdicts())
                        .extracting(FilterSubmission::vacancyId)
                        .containsExactly("v2");
                assertThat(answered.invalid()).singleElement().satisfies(part -> {
                    assertThat(part.id()).isEqualTo("v1");
                    assertThat(part.problem()).startsWith(problem);
                });
            });
        }

        @Test
        void filter_passWithBlankRule_isAPass() {
            FilterReply reply = answering("""
                    {"verdicts": [{"vacancyId": "v1", "role": "R", "verdict": "pass",
                      "rules": [{"criterion": "", "quote": ""}]}], "places": []}""");

            assertThat(reply)
                    .isInstanceOfSatisfying(
                            FilterReply.Answered.class,
                            answered -> assertThat(answered.verdicts())
                                    .containsExactly(new FilterSubmission(
                                            "v1", "R", new FilterVerdict(Verdict.PASS, List.of(), List.of()))));
        }

        static Stream<Arguments> invalidVerdict() {
            return Stream.of(
                    Arguments.of(
                            "{\"vacancyId\": \"v1\", \"role\": \"R\", \"verdict\": \"maybe\"}",
                            "Vacancy v1: Unknown Verdict maybe"),
                    Arguments.of("{\"vacancyId\": \"v1\", \"role\": \"R\", \"verdict\": \"reject\"}", "Vacancy v1: "),
                    Arguments.of(
                            "{\"vacancyId\": \"v1\", \"role\": \"R\", \"verdict\": \"reject\","
                                    + " \"rules\": [{\"criterion\": \" \", \"quote\": \"q\"}]}",
                            "Vacancy v1: The field criterion is blank"),
                    Arguments.of(
                            "{\"vacancyId\": \"v1\", \"role\": \"R\", \"verdict\": \"pass\", \"rules\": \"none\"}",
                            "Vacancy v1: it does not follow the schema"));
        }
    }

    private static final Company COMPANY = CompanyFixture.create()
            .withAliases("Example")
            .withRedFlags(new Company.RedFlag("Layoffs", "https://example.com/news", YearMonth.of(2026, 10)))
            .build();
    private static final Vacancy EARLIER = VacancyFixture.create().withId("v0").build();
    private static final Batch RATING_BATCH = new Batch(
            "b2",
            EvaluationStage.RATING,
            Instant.parse("2026-12-05T10:30:00Z"),
            Journey.CRITERIA,
            List.of(VACANCY),
            List.of(COMPANY),
            new SpellingBatch(List.of(), List.of()),
            Map.of());
    private static final RatingCall RATING_CALL = new RatingCall(
            new ModelTarget(ProviderKind.ANTHROPIC, KEY, ModelTableFixture.SONNET, false),
            "Rate.",
            MainLanguage.EN,
            RATING_BATCH,
            LocalDate.of(2026, 12, 5),
            List.of(EARLIER),
            List.of());
    private static final BriefCall BRIEF_CALL = new BriefCall(
            new ModelTarget(ProviderKind.ANTHROPIC, KEY, ModelTableFixture.SONNET, true),
            "Write a brief.",
            MainLanguage.DE,
            "Example Post AG",
            List.of("Example"),
            "Bern",
            List.of());

    private static final ModelTarget THINKS_EVERYWHERE = new ModelTarget(
            ProviderKind.ANTHROPIC, KEY, ModelTableFixture.HAIKU, Effort.LOW, false, false, CallCancel.NEVER);

    private static final ModelTarget THINKS_ONLY_TO_RATE = new ModelTarget(
            ProviderKind.ANTHROPIC, KEY, ModelTableFixture.HAIKU, Effort.LOW, true, false, CallCancel.NEVER);

    private static ModelTarget targetOfTable(String model) {
        KnownModel known = new ModelTableResources(JSON)
                .table(ProviderKind.ANTHROPIC)
                .flatMap(table -> table.find(model))
                .orElseThrow();
        return new ModelTarget(
                ProviderKind.ANTHROPIC,
                KEY,
                model,
                known.defaultEffort(),
                known.forcedToolChoice(),
                known.ratingForcedToolChoice(),
                CallCancel.NEVER);
    }

    private static RatingCall ratingBy(ModelTarget target) {
        return new RatingCall(
                target,
                RATING_CALL.guide(),
                RATING_CALL.language(),
                RATING_CALL.batch(),
                RATING_CALL.today(),
                RATING_CALL.duplicates(),
                RATING_CALL.corrections());
    }

    private RatingReply rating(@Nullable String toolInput) {
        client.answers(toolInput == null ? null : JSON.readTree(toolInput));
        return evaluation.rate(RATING_CALL);
    }

    private static final TranslationCall TRANSLATION_CALL = new TranslationCall(
            new ModelTarget(ProviderKind.ANTHROPIC, KEY, ModelTableFixture.HAIKU, true),
            "Translate.",
            MainLanguage.RU,
            VacancyFixture.TEXT);

    private TranslationReply translation(@Nullable String toolInput) {
        client.answers(toolInput == null ? null : JSON.readTree(toolInput));
        return evaluation.translate(TRANSLATION_CALL);
    }

    private BriefReply brief(@Nullable String toolInput) {
        client.answers(toolInput == null ? null : JSON.readTree(toolInput));
        return evaluation.brief(BRIEF_CALL);
    }

    @Nested
    class ModelThatThinksOnlyToRate {

        @Test
        void filter_isMadeToCallTool() {
            evaluation.filter(new FilterCall(THINKS_ONLY_TO_RATE, GUIDE, MainLanguage.DE, BATCH, List.of()));

            assertThat(client.request().tool().forced()).isTrue();
        }

        @Test
        void checkRejections_isMadeToCallTool() {
            evaluation.checkRejections(new RejectionCheckCall(
                    THINKS_ONLY_TO_RATE,
                    GUIDE,
                    BATCH,
                    List.of(new RejectionClaim(
                            "1",
                            "v1",
                            new Criteria.HardRule("level", "Level", "Junior, Mid", null, "Senior"),
                            "Java and Spring")),
                    List.of()));

            assertThat(client.request().tool().forced()).isTrue();
        }

        @Test
        void translate_isMadeToCallTool() {
            evaluation.translate(
                    new TranslationCall(THINKS_ONLY_TO_RATE, "Translate.", MainLanguage.RU, VacancyFixture.TEXT));

            assertThat(client.request().tool().forced()).isTrue();
        }

        @Test
        void brief_correction_isMadeToCallTool() {
            evaluation.brief(new BriefCall(
                    THINKS_ONLY_TO_RATE,
                    "Write a brief.",
                    MainLanguage.DE,
                    "Example Post AG",
                    List.of(),
                    null,
                    List.of(new ModelCorrection("{\"text\":\"Parcels.\"}", "not in German"))));

            assertThat(client.request().tool().forced()).isTrue();
        }
    }

    @Nested
    class RejectionCheck {

        private static final Criteria.HardRule LEVEL =
                new Criteria.HardRule("level", "Level", "Junior, Mid", null, "Senior, Lead, Staff, Principal");
        private static final String CONFIRMED_LEVEL = """
                {"claim": "1", "states": "a junior role", "failCase": "Junior", "breaks": "yes"}""";
        private static final ClaimAnswer LEVEL_CONFIRMED =
                new ClaimAnswer("1", "a junior role", "Junior", ClaimAnswer.Breaks.YES);

        private RejectionCheckCall checkCall(List<ModelCorrection> corrections) {
            return checkCall(corrections, Map.of());
        }

        private RejectionCheckCall checkCall(List<ModelCorrection> corrections, Map<String, CityPlaces> located) {
            Batch withTwoVacancies = new Batch(
                    BATCH.id(),
                    BATCH.stage(),
                    BATCH.leasedUntil(),
                    BATCH.criteria(),
                    List.of(EXAMPLE, VACANCY),
                    List.of(),
                    BATCH.places(),
                    located);
            return new RejectionCheckCall(
                    new ModelTarget(ProviderKind.ANTHROPIC, KEY, ModelTableFixture.HAIKU, true),
                    GUIDE,
                    withTwoVacancies,
                    List.of(new RejectionClaim("1", "v1", LEVEL, "Java and Spring")),
                    corrections);
        }

        private RejectionCheckReply checking(@Nullable String toolInput) {
            client.answers(toolInput == null ? null : JSON.readTree(toolInput));
            return evaluation.checkRejections(checkCall(List.of()));
        }

        @Test
        void checkRejections_sendsGuideThenCachedNotes() {
            evaluation.checkRejections(checkCall(List.of()));

            ProviderRequest request = client.request();
            assertThat(request.system()).extracting(SystemBlock::cached).containsExactly(false, true);
            assertThat(request.system().getFirst().text()).isEqualTo(GUIDE);
            assertThat(request.system().get(1).text())
                    .startsWith("The notes of the user on the criteria:\n{\"notes\":")
                    .doesNotContain("hardRules");
        }

        @Test
        void checkRejections_sendsOnlyRejectedVacancyWithItsClaim() {
            evaluation.checkRejections(checkCall(List.of()));

            assertThat(client.request().turns())
                    .singleElement()
                    .extracting(turn -> jsonAfterFirstLine(turn.text()))
                    .isEqualTo(JSON.readTree("""
                            {"vacancies": [{"id": "v1", "company": "Example AG", "role": "Senior Software Engineer",
                               "city": "Bern", "postedAt": "2026-11-13",
                               "attrs": {"salaryFrom": null, "salaryTo": null, "currency": null, "language": null,
                                 "workplace": null, "employmentType": null},
                               "text": "We build payment systems in Java and Spring. German is a plus."}],
                             "claims": [{"claim": "1", "vacancyId": "v1",
                               "rule": {"label": "Level", "fail": "Junior, Mid", "unclear": null,
                                 "pass": "Senior, Lead, Staff, Principal"},
                               "quote": "Java and Spring"}]}"""));
        }

        @Test
        void checkRejections_cityThatGetsNoPlace_isNotSent() {
            evaluation.checkRejections(checkCall(List.of(), Map.of("v1", new CityPlaces.NoPlace("bern"))));

            assertThat(client.request().turns().getFirst().text())
                    .contains("\"id\":\"v1\"")
                    .contains("\"city\":null")
                    .doesNotContain("Bern");
        }

        @Test
        void checkRejections_asksForItsOwnTool() {
            evaluation.checkRejections(checkCall(List.of()));

            ProviderRequest request = client.request();
            assertThat(request.model()).isEqualTo(ModelTableFixture.HAIKU);
            assertThat(request.tool().name()).isEqualTo("submit_filter_check");
            assertThat(Schemas.fieldsOf(request.tool().schema()))
                    .isEqualTo(Schemas.fieldsOf(Schemas.read("submit_filter_check")));
            assertThat(request.webSearches()).isNull();
        }

        @Test
        void checkRejections_correction_followsClaimsAsAnswerAndProblem() {
            evaluation.checkRejections(checkCall(List.of(new ModelCorrection("{}", "missing: [1]"))));

            assertThat(client.request().turns().get(2).text())
                    .isEqualTo("The server did not take this answer: missing: [1]\n"
                            + "Call the tool again with the whole answer corrected.");
        }

        @Test
        void checkRejections_toolInput_readsAnswers() {
            RejectionCheckReply reply = checking("""
                    {"claims": [%s, {"claim": "2", "states": "", "failCase": "", "breaks": "unsure"}]}""".formatted(CONFIRMED_LEVEL));

            assertThat(reply).isInstanceOfSatisfying(RejectionCheckReply.Answered.class, answered -> {
                assertThat(answered.answers())
                        .containsExactly(LEVEL_CONFIRMED, new ClaimAnswer("2", "", "", ClaimAnswer.Breaks.UNSURE));
                assertThat(answered.invalid()).isEmpty();
                assertThat(answered.usage()).isEqualTo(USAGE);
            });
        }

        @ParameterizedTest
        @ValueSource(
                strings = {
                    "{\"claim\": \"2\", \"states\": \"s\", \"failCase\": \"Mid\"}",
                    "{\"claim\": \"2\", \"states\": \"s\", \"breaks\": \"yes\"}",
                    "{\"claim\": \"2\", \"failCase\": \"Mid\", \"breaks\": \"yes\"}",
                    "{\"claim\": \"2\", \"states\": \"s\", \"failCase\": \"Mid\", \"breaks\": \"maybe\"}"
                })
        void checkRejections_oneAnswerNotInShape_keepsOthersAndNamesIt(String answer) {
            RejectionCheckReply reply = checking("{\"claims\": [%s, %s]}".formatted(CONFIRMED_LEVEL, answer));

            assertThat(reply).isInstanceOfSatisfying(RejectionCheckReply.Answered.class, answered -> {
                assertThat(answered.answers()).containsExactly(LEVEL_CONFIRMED);
                assertThat(answered.invalid()).extracting(InvalidPart::id).containsExactly("2");
            });
        }

        @Test
        void checkRejections_noToolCall_isMalformedWithText() {
            RejectionCheckReply reply = checking(null);

            assertThat(reply)
                    .isEqualTo(new RejectionCheckReply.Malformed(
                            "You ended your turn (end_turn) without calling the tool submit_filter_check",
                            USAGE,
                            "I think they all pass.",
                            "end_turn"));
        }
    }

    @Nested
    class Rating {

        private static final String UNMARKED_MINUS_3 =
                "minusFound names the numbers [3], which are not in minus. A number goes into plus or minus first; plusFound, minusFound and minusQuotes only add to it. If the rule of a number applies, put the number into plus or minus; if it does not, remove the entry";

        @Test
        void rate_sendsGuideThenCachedCriteriaWithWeights() {
            evaluation.rate(RATING_CALL);

            ProviderRequest request = client.request();
            assertThat(request.system()).extracting(SystemBlock::cached).containsExactly(false, true);
            assertThat(request.system().get(1).text())
                    .contains("{\"n\":5,\"text\":\"Company red flags in the last 12 months\",\"weight\":-2}")
                    .contains("\"lowest\":-10,\"highest\":9");
        }

        @Test
        void rate_sendsVacanciesCompaniesAndEarlierVacancies() {
            evaluation.rate(RATING_CALL);

            String text = client.request().turns().getFirst().text();
            assertThat(text).startsWith("Today is 2026-12-05.");
            JsonNode batch = jsonAfterFirstLine(text);
            assertThat(batch.path("vacancies").get(0).path("text").asString()).isEqualTo(VacancyFixture.TEXT);
            assertThat(batch.path("companies").get(0).path("redFlags")).isEqualTo(JSON.readTree("""
                    [{"fact": "Layoffs", "source": "https://example.com/news", "date": "2026-10", "recent": true}]"""));
            assertThat(batch.path("earlier")).isEqualTo(JSON.readTree("""
                    [{"id": "v0", "role": "Senior Software Engineer", "company": "Example AG",
                      "status": "discovered"}]"""));
        }

        @Test
        void rate_asksForSubmitRatingWithoutSearch() {
            evaluation.rate(RATING_CALL);

            ProviderRequest request = client.request();
            assertThat(request.model()).isEqualTo(ModelTableFixture.SONNET);
            assertThat(request.tool().name()).isEqualTo("submit_rating");
            assertThat(Schemas.fieldsOf(request.tool().schema()))
                    .isEqualTo(Schemas.fieldsOf(Schemas.read("submit_rating")));
            assertThat(request.webSearches()).isNull();
            assertThat(request.maxTokens()).isEqualTo(8_000);
        }

        @ParameterizedTest
        @CsvSource({
            "claude-haiku-5-5, false, 24000",
            "claude-haiku-4-5-20251001, true, 8000",
            "claude-sonnet-5-5, false, 8000",
            "claude-sonnet-5, true, 8000",
            "claude-opus-5-5, false, 8000",
            "claude-opus-5, true, 8000"
        })
        void rate_modelOfTiers_isMadeToCallToolOrLeftToThink(String model, boolean forced, int maxTokens) {
            evaluation.rate(ratingBy(targetOfTable(model)));

            ProviderRequest request = client.request();
            assertThat(request.tool().forced()).isEqualTo(forced);
            assertThat(request.maxTokens()).isEqualTo(maxTokens);
        }

        @ParameterizedTest
        @ValueSource(
                strings = {
                    "claude-haiku-4-5-20251001",
                    "claude-sonnet-5-5",
                    "claude-sonnet-5",
                    "claude-opus-5-5",
                    "claude-opus-5"
                })
        void rate_otherModelOfTiers_isInstructedByGuideAndCriteriaAlone(String model) {
            RatingCall call = ratingBy(targetOfTable(model));

            evaluation.rate(call);

            assertThat(client.request().system())
                    .containsExactly(
                            new SystemBlock(call.guide(), false),
                            new SystemBlock(RatingPrompt.criteria(call, JSON), true));
        }

        @Test
        void rate_economyModel_isToldWhatPlainBreachIsAfterTheGuide() {
            RatingCall call = ratingBy(targetOfTable(ModelTableFixture.HAIKU));

            evaluation.rate(call);

            assertThat(client.request().system())
                    .containsExactly(
                            new SystemBlock(call.guide(), false),
                            new SystemBlock(RatingPrompt.PLAIN_BREACH, false),
                            new SystemBlock(RatingPrompt.criteria(call, JSON), true));
        }

        @Test
        void rate_modelThatThinksOnlyToRate_changesNothingElseInTheRequest() {
            evaluation.rate(ratingBy(THINKS_EVERYWHERE));
            ProviderRequest thinkingEverywhere = client.request();

            evaluation.rate(ratingBy(THINKS_ONLY_TO_RATE));

            assertThat(client.request())
                    .usingRecursiveComparison()
                    .ignoringFields("maxTokens", "system")
                    .isEqualTo(thinkingEverywhere);
        }

        @Test
        void rate_ratingAndRejection_readAsSubmissions() {
            RatingReply reply = rating("""
                    {"ratings": [
                      {"vacancyId": "v1", "verdict": "rate", "plus": [1, 2], "minus": [3], "marks": ["office"], "other": "Agency post",
                       "summary": "Payments in Java", "minusQuotes": [{"n": 3, "quote": "German is a plus."}]},
                      {"vacancyId": "v2", "verdict": "reject", "reject": {"criterion": "level", "quote": "Junior role"}}]}""");

            assertThat(reply)
                    .isEqualTo(new RatingReply.Answered(
                            List.of(
                                    new RatingSubmission(
                                            "v1",
                                            new RatingVerdict(
                                                    List.of(1, 2),
                                                    List.of(3),
                                                    List.of(
                                                            Criteria.Mark.of("office"),
                                                            Criteria.Mark.other("Agency post")),
                                                    "Payments in Java",
                                                    List.of(new MinusQuote(3, "German is a plus.")))),
                                    new RatingSubmission("v2", new RatingRejection("level", "Junior role"))),
                            USAGE,
                            JSON.writeValueAsString(JSON.readTree("""
                                    {"ratings": [
                                      {"vacancyId": "v1", "verdict": "rate", "plus": [1, 2], "minus": [3], "marks": ["office"],
                                       "other": "Agency post", "summary": "Payments in Java",
                                       "minusQuotes": [{"n": 3, "quote": "German is a plus."}]},
                                      {"vacancyId": "v2", "verdict": "reject", "reject": {"criterion": "level", "quote": "Junior role"}}]}""")),
                            List.of(),
                            List.of(),
                            List.of(),
                            "tool_use",
                            0));
        }

        @ParameterizedTest
        @ValueSource(
                strings = {
                    "null",
                    "{}",
                    "{\"criterion\": \"\", \"quote\": \"\"}",
                    "{\"criterion\": \" \", \"quote\": \" \", \"found\": \"\"}"
                })
        void rate_nullOrBlankReject_readsTheRating(String reject) {
            RatingReply reply =
                    rating("{\"ratings\": [{\"vacancyId\": \"v1\", \"verdict\": \"rate\", \"plus\": [1], \"minus\": [],"
                            + " \"summary\": \"Fits\", \"reject\": " + reject + "}]}");

            assertThat(reply).isInstanceOfSatisfying(RatingReply.Answered.class, answered -> {
                assertThat(answered.invalid()).isEmpty();
                assertThat(answered.ratings())
                        .containsExactly(new RatingSubmission(
                                "v1", new RatingVerdict(List.of(1), List.of(), List.of(), "Fits")));
            });
        }

        @ParameterizedTest
        @CsvSource(
                delimiter = ';',
                value = {
                    "{\"criterion\": \"\", \"quote\": \"Junior role\"}; reject.criterion is blank",
                    "{\"criterion\": \"level\", \"quote\": \" \"}; reject.quote is blank",
                    "{\"criterion\": \"level\"}; reject.quote is missing",
                    "{\"found\": \"Junior level\"}; reject.criterion is missing"
                })
        void rate_partlyFilledReject_isNotTakenAndSaysWhatToDo(String reject, String problem) {
            RatingReply reply = rating(
                    "{\"ratings\": [{\"vacancyId\": \"v1\", \"verdict\": \"reject\", \"plus\": [1], \"summary\": \"Fits\","
                            + " \"reject\": " + reject + "}]}");

            assertThat(reply).isInstanceOfSatisfying(RatingReply.Answered.class, answered -> {
                assertThat(answered.ratings()).isEmpty();
                assertThat(answered.invalid())
                        .containsExactly(
                                new InvalidPart("v1", "Vacancy v1: The field " + problem + ". " + WHAT_TO_SEND));
            });
        }

        @Test
        void rate_findings_readIntoTheVerdict() {
            RatingReply reply = rating("""
                    {"ratings": [{"vacancyId": "v1", "verdict": "rate", "plus": [1], "minus": [3], "summary": "Payments in Java",
                      "plusFound": [{"n": 1, "words": "Staff scope"}],
                      "minusFound": [{"n": 3, "words": "German required"}],
                      "minusQuotes": [{"n": 3, "quote": ""}]}]}""");

            assertThat(reply)
                    .isInstanceOfSatisfying(
                            RatingReply.Answered.class,
                            answered -> assertThat(answered.ratings())
                                    .containsExactly(new RatingSubmission(
                                            "v1",
                                            new RatingVerdict(
                                                    List.of(1),
                                                    List.of(3),
                                                    List.of(),
                                                    "Payments in Java",
                                                    List.of(),
                                                    List.of(new Finding(1, "Staff scope")),
                                                    List.of(new Finding(3, "German required"))))));
        }

        @Test
        void rate_rejectWithFound_readsItIntoTheRejection() {
            RatingReply reply = rating("""
                    {"ratings": [{"vacancyId": "v2", "verdict": "reject",
                      "reject": {"criterion": "level", "quote": "Junior role", "found": "Junior level"}}]}""");

            assertThat(reply)
                    .isInstanceOfSatisfying(
                            RatingReply.Answered.class,
                            answered -> assertThat(answered.ratings())
                                    .containsExactly(new RatingSubmission(
                                            "v2", new RatingRejection("level", "Junior role", "Junior level"))));
        }

        @Test
        void rate_findingsAndQuotesNotInForm_areLeftOutOrKeptWhole() {
            RatingReply reply = rating("""
                    {"ratings": [{"vacancyId": "v1", "verdict": "rate", "plus": [1, 2], "minus": [3], "summary": "Payments in Java",
                      "marks": ["level"],
                      "plusFound": [{"n": 1}, {"n": 2, "words": "Java and Spring, some Go"},
                        {"n": 2, "words": "Java"}, {"n": 4, "words": " "}, {"words": "Own product"}],
                      "minusFound": [{"n": 3, "words": " "}],
                      "minusQuotes": [{"n": 1, "quote": " "}, {"n": 3, "quote": "German is a plus."},
                        {"n": 3, "quote": "Java."}]}]}""");

            assertThat(reply).isInstanceOfSatisfying(RatingReply.Answered.class, answered -> {
                assertThat(answered.invalid()).isEmpty();
                assertThat(answered.ratings())
                        .containsExactly(new RatingSubmission(
                                "v1",
                                new RatingVerdict(
                                        List.of(1, 2),
                                        List.of(3),
                                        List.of(),
                                        "Payments in Java",
                                        List.of(new MinusQuote(3, "German is a plus.")),
                                        List.of(new Finding(2, "Java and Spring, some Go")),
                                        List.of())));
            });
        }

        @ParameterizedTest
        @ValueSource(strings = {"", " "})
        void rate_minusWithEmptyQuote_isTakenWithoutAQuote(String quote) {
            RatingReply reply = rating(
                    "{\"ratings\": [{\"vacancyId\": \"v1\", \"verdict\": \"rate\", \"plus\": [1], \"minus\": [3],"
                            + " \"summary\": \"Payments in Java\", \"minusQuotes\": [{\"n\": 3, \"quote\": \"" + quote
                            + "\"}]}]}");

            assertThat(reply).isInstanceOfSatisfying(RatingReply.Answered.class, answered -> {
                assertThat(answered.invalid()).isEmpty();
                assertThat(answered.unquoted()).isEmpty();
                assertThat(answered.ratings())
                        .containsExactly(new RatingSubmission(
                                "v1", new RatingVerdict(List.of(1), List.of(3), List.of(), "Payments in Java")));
            });
        }

        @ParameterizedTest
        @CsvSource(
                delimiter = ';',
                value = {
                    "\"plus\": [1]; [2, 3]",
                    "\"minusQuotes\": null; [2, 3]",
                    "\"minusQuotes\": []; [2, 3]",
                    "\"minusQuotes\": [{\"n\": 2, \"quote\": \"\"}]; [3]",
                    "\"minusQuotes\": [{\"n\": 2, \"quote\": \"\"}, {\"n\": 3}]; [3]"
                })
        void rate_minusWithoutQuoteEntry_namesItsNumberAndGivesTheRatingAsUnquoted(String quotes, String numbers) {
            RatingReply reply = rating(
                    "{\"ratings\": [{\"vacancyId\": \"v1\", \"verdict\": \"rate\", \"plus\": [1], \"minus\": [3, 2],"
                            + " \"summary\": \"Consulting\", " + quotes + "}]}");

            assertThat(reply).isInstanceOfSatisfying(RatingReply.Answered.class, answered -> {
                assertThat(answered.ratings()).isEmpty();
                assertThat(answered.invalid())
                        .containsExactly(new InvalidPart(
                                "v1",
                                "Vacancy v1: The field minusQuotes has no entry for the numbers " + numbers
                                        + " of minus. Give the rating again with one entry for every number in minus:"
                                        + " a short quote copied character for character from the text, or an empty"
                                        + " quote when the text does not show the minus in words. Never make a quote"
                                        + " up and never give a loosely related sentence"));
                assertThat(answered.unquoted())
                        .containsExactly(new RatingSubmission(
                                "v1", new RatingVerdict(List.of(1), List.of(3, 2), List.of(), "Consulting")));
            });
        }

        @Test
        void rate_unknownMinusWithoutQuoteEntry_isNoUnquotedRating() {
            RatingReply reply = rating("""
                    {"ratings": [{"vacancyId": "v1", "verdict": "rate", "plus": [1], "minus": [99], "summary": "Payments in Java",
                      "minusQuotes": []}]}""");

            assertThat(reply).isInstanceOfSatisfying(RatingReply.Answered.class, answered -> {
                assertThat(answered.ratings()).isEmpty();
                assertThat(answered.unquoted()).isEmpty();
                assertThat(answered.invalid())
                        .singleElement()
                        .extracting(InvalidPart::problem)
                        .asString()
                        .contains("99")
                        .doesNotContain("minusQuotes");
            });
        }

        @Test
        void rate_summaryMissingInOneRating_keepsOthersAndNamesIt() {
            RatingReply reply = rating("""
                    {"ratings": [{"vacancyId": "v1", "verdict": "rate", "plus": [1], "minus": []},
                      {"vacancyId": "v2", "verdict": "reject", "reject": {"criterion": "level", "quote": "Junior role"}}]}""");

            assertThat(reply).isInstanceOfSatisfying(RatingReply.Answered.class, answered -> {
                assertThat(answered.ratings())
                        .containsExactly(new RatingSubmission("v2", new RatingRejection("level", "Junior role")));
                assertThat(answered.invalid())
                        .containsExactly(new InvalidPart(
                                "v1",
                                "Vacancy v1: The field summary is missing. A rating needs one line in English on"
                                        + " what the job is and why it fits or not"));
            });
        }

        @Test
        void rate_emptySummaryAndUnmarkedMinus_namesBothTheSummaryFirst() {
            RatingReply reply = rating("""
                    {"ratings": [{"vacancyId": "v1", "verdict": "rate", "plus": [1], "minus": [], "summary": "",
                      "minusFound": [{"n": 3, "words": "Agency"}]}]}""");

            assertThat(reply).isInstanceOfSatisfying(RatingReply.Answered.class, answered -> {
                assertThat(answered.ratings()).isEmpty();
                assertThat(answered.trimmed()).isEmpty();
                assertThat(answered.invalid())
                        .containsExactly(new InvalidPart(
                                "v1",
                                "Vacancy v1: The rating has 2 faults; correct all of them in one answer: (1) The field"
                                        + " summary is empty. A rating needs one line in English on what the job is"
                                        + " and why it fits or not; (2) %s".formatted(UNMARKED_MINUS_3)));
            });
        }

        @Test
        void rate_unmarkedFindingsBesideAGivenSummary_giveTheRatingWithoutThem() {
            RatingReply reply = rating("""
                    {"ratings": [{"vacancyId": "v1", "verdict": "rate", "plus": [], "minus": [], "summary": "Payments in Java",
                      "plusFound": [{"n": 2, "words": "Java"}], "minusFound": [{"n": 3, "words": "Agency"}]}]}""");

            assertThat(reply).isInstanceOfSatisfying(RatingReply.Answered.class, answered -> {
                assertThat(answered.ratings()).isEmpty();
                assertThat(answered.trimmed())
                        .containsExactly(new RatingReply.Trimmed(
                                new RatingSubmission(
                                        "v1",
                                        new RatingVerdict(
                                                List.of(),
                                                List.of(),
                                                List.of(),
                                                "Payments in Java",
                                                List.of(),
                                                List.of(),
                                                List.of())),
                                "plusFound [2], minusFound [3]"));
            });
        }

        @Test
        void rate_summaryInAnotherLanguageThanTheUsers_keepsOthersAndSendsItBack() {
            RatingReply reply = rating("""
                    {"ratings": [{"vacancyId": "v1", "verdict": "rate", "plus": [1], "minus": [],
                        "summary": "Gute Stelle mit Verantwortung für die Architektur und das Team."},
                      {"vacancyId": "v2", "verdict": "reject", "reject": {"criterion": "level", "quote": "Junior role"}}]}""");

            assertThat(reply).isInstanceOfSatisfying(RatingReply.Answered.class, answered -> {
                assertThat(answered.ratings())
                        .containsExactly(new RatingSubmission("v2", new RatingRejection("level", "Junior role")));
                assertThat(answered.invalid())
                        .containsExactly(new InvalidPart(
                                "v1",
                                "Vacancy v1: The summary is not written in English, the user's language: write it in "
                                        + "English; quotes in it stay as they are"));
            });
        }

        @ParameterizedTest
        @CsvSource(
                delimiter = ';',
                value = {
                    "\"plusFound\": [{\"n\": 1, \"words\": \"Staff scope\"}], \"minusFound\": []; fields plus and minus are",
                    "\"minus\": []; field plus is",
                    "\"plus\": [1]; field minus is",
                    "\"plus\": [1], \"minus\": null; field minus is"
                })
        void rate_ratingWithoutPlusOrMinus_isNotTakenAndSaysWhatToSend(String fields, String missing) {
            RatingReply reply =
                    rating("{\"ratings\": [{\"vacancyId\": \"v1\", \"verdict\": \"rate\", \"summary\": \"Fits\", "
                            + fields + "}]}");

            assertThat(reply).isInstanceOfSatisfying(RatingReply.Answered.class, answered -> {
                assertThat(answered.ratings()).isEmpty();
                assertThat(answered.invalid())
                        .containsExactly(new InvalidPart(
                                "v1",
                                "Vacancy v1: The " + missing + " missing. Every rating gives plus and minus:"
                                        + " the numbers of the rules that apply, [] when none does; only these numbers"
                                        + " make the score"));
            });
        }

        @ParameterizedTest
        @CsvSource(
                delimiter = ';',
                value = {
                    "\"plusFound\": [{\"n\": 2, \"words\": \"Java\"}]; plusFound names the numbers [2], which are not in"
                            + " plus",
                    "\"minusFound\": [{\"n\": 4, \"words\": \"Agency\"}]; minusFound names the numbers [4], which are not"
                            + " in minus",
                    "\"minusQuotes\": [{\"n\": 4, \"quote\": \"Agency.\"}]; minusQuotes names the numbers [4], which are"
                            + " not in minus"
                })
        void rate_findingOrQuoteOfNumberNotGiven_isNotTakenAndNamesIt(String entry, String fault) {
            RatingReply reply =
                    rating("{\"ratings\": [{\"vacancyId\": \"v1\", \"verdict\": \"rate\", \"plus\": [1], \"minus\": [],"
                            + " \"summary\": \"Fits\", " + entry + "}]}");

            assertThat(reply).isInstanceOfSatisfying(RatingReply.Answered.class, answered -> {
                assertThat(answered.ratings()).isEmpty();
                assertThat(answered.invalid())
                        .containsExactly(new InvalidPart(
                                "v1",
                                "Vacancy v1: " + fault + ". A number goes into plus or minus first; plusFound,"
                                        + " minusFound and minusQuotes only add to it. If the rule of a number applies,"
                                        + " put the number into plus or minus; if it does not, remove the entry"));
            });
        }

        @Test
        void rate_numbersMissingFromBothArrays_namesEveryFieldAtOnce() {
            RatingReply reply = rating("""
                    {"ratings": [{"vacancyId": "v1", "verdict": "rate", "plus": [], "minus": [], "summary": "Fits",
                      "plusFound": [{"n": 2, "words": "Java"}, {"n": 1, "words": "Staff scope"}],
                      "minusQuotes": [{"n": 3, "quote": "German is a plus."}]}]}""");

            assertThat(reply)
                    .isInstanceOfSatisfying(
                            RatingReply.Answered.class,
                            answered -> assertThat(answered.invalid())
                                    .extracting(InvalidPart::problem)
                                    .singleElement()
                                    .asString()
                                    .startsWith("Vacancy v1: plusFound names the numbers [1, 2], which are not in plus;"
                                            + " minusQuotes names the numbers [3], which are not in minus."));
        }

        @Test
        void rate_entriesOfNumbersNotMarked_alsoGivesTheRatingWithoutThem() {
            RatingReply reply = rating("""
                    {"ratings": [{"vacancyId": "v1", "verdict": "rate", "plus": [1], "minus": [3], "summary": "Payments in Java",
                      "plusFound": [{"n": 1, "words": "Staff scope"}, {"n": 2, "words": "Java"}],
                      "minusFound": [{"n": 99, "words": "Agency"}, {"n": 3, "words": "German required"}],
                      "minusQuotes": [{"n": 3, "quote": "German is a plus."}, {"n": 4, "quote": "Agency."}]}]}""");

            assertThat(reply).isInstanceOfSatisfying(RatingReply.Answered.class, answered -> {
                assertThat(answered.ratings()).isEmpty();
                assertThat(answered.trimmed())
                        .containsExactly(new RatingReply.Trimmed(
                                new RatingSubmission(
                                        "v1",
                                        new RatingVerdict(
                                                List.of(1),
                                                List.of(3),
                                                List.of(),
                                                "Payments in Java",
                                                List.of(new MinusQuote(3, "German is a plus.")),
                                                List.of(new Finding(1, "Staff scope")),
                                                List.of(new Finding(3, "German required")))),
                                "plusFound [2], minusFound [99], minusQuotes [4]"));
            });
        }

        @ParameterizedTest
        @ValueSource(
                strings = {
                    "\"plus\": [1], \"minus\": []",
                    "\"plus\": [1], \"minus\": [], \"summary\": \" \"",
                    "\"plus\": [1], \"minus\": [], \"summary\": \"placeholder\"",
                    "\"minus\": [], \"summary\": \"Fits\"",
                    "\"plus\": [1], \"summary\": \"Fits\""
                })
        void rate_anotherFaultBesideAnUnmarkedNumber_givesNoTrimmedRating(String fields) {
            RatingReply reply = rating("{\"ratings\": [{\"vacancyId\": \"v1\", \"verdict\": \"rate\", " + fields
                    + ", \"minusFound\": [{\"n\": 3, \"words\": \"Agency\"}]}]}");

            assertThat(reply).isInstanceOfSatisfying(RatingReply.Answered.class, answered -> {
                assertThat(answered.invalid()).hasSize(1);
                assertThat(answered.trimmed()).isEmpty();
            });
        }

        @ParameterizedTest
        @CsvSource(
                delimiter = ';',
                value = {
                    "\"summary\": \"Rejected: Level fails\"; The field verdict is missing",
                    "\"verdict\": null, \"summary\": \"Fits\"; The field verdict is missing",
                    "\"verdict\": \"maybe\", \"summary\": \"Fits\"; The verdict maybe is unknown",
                    "\"verdict\": \"\", \"summary\": \"Fits\"; The field verdict is missing",
                    "\"verdict\": \"reject\", \"summary\": \"\"; The verdict is reject, but reject is missing or blank",
                    "\"verdict\": \"reject\", \"reject\": null; The verdict is reject, but reject is missing or blank",
                    "\"verdict\": \"reject\", \"reject\": {\"criterion\": \"\", \"quote\": \"\"}; The verdict is reject, but reject is missing or blank",
                    "\"verdict\": \"rate\", \"summary\": \"Fits\", \"reject\": {\"criterion\": \"level\", \"quote\": \"Junior role\"}; The verdict is rate, but reject is filled",
                    "\"reject\": {\"criterion\": \"level\", \"quote\": \"Junior role\"}; The field verdict is missing"
                })
        void rate_verdictMissingOrAgainstReject_isNotTakenAndSaysWhatToSend(String fields, String problem) {
            RatingReply reply =
                    rating("{\"ratings\": [{\"vacancyId\": \"v1\", \"plus\": [], \"minus\": [], " + fields + "}]}");

            assertThat(reply).isInstanceOfSatisfying(RatingReply.Answered.class, answered -> {
                assertThat(answered.ratings()).isEmpty();
                assertThat(answered.trimmed()).isEmpty();
                assertThat(answered.unquoted()).isEmpty();
                assertThat(answered.invalid())
                        .containsExactly(new InvalidPart("v1", "Vacancy v1: " + problem + ". " + WHAT_TO_SEND));
            });
        }

        @Test
        void rate_verdictMissingBesideOtherFaults_namesAllTheVerdictFirst() {
            RatingReply reply = rating("""
                    {"ratings": [{"vacancyId": "v1", "plus": [1], "minus": [], "summary": "",
                      "minusFound": [{"n": 3, "words": "Agency"}]}]}""");

            assertThat(reply).isInstanceOfSatisfying(RatingReply.Answered.class, answered -> {
                assertThat(answered.trimmed()).isEmpty();
                assertThat(answered.invalid())
                        .singleElement()
                        .extracting(InvalidPart::problem)
                        .asString()
                        .containsSubsequence(
                                "3 faults",
                                "(1) The field verdict is missing",
                                "(2) The field summary is empty",
                                "(3) minusFound names the numbers [3]");
            });
        }

        @Test
        void rate_rejectionWithNumbersOfARating_isTakenAsRejection() {
            RatingReply reply = rating("""
                    {"ratings": [{"vacancyId": "v1", "verdict": "reject", "plus": [], "minus": [3], "summary": "",
                      "minusFound": [{"n": 4, "words": "Agency"}],
                      "reject": {"criterion": "level", "quote": "Junior role"}}]}""");

            assertThat(reply).isInstanceOfSatisfying(RatingReply.Answered.class, answered -> {
                assertThat(answered.invalid()).isEmpty();
                assertThat(answered.ratings())
                        .containsExactly(new RatingSubmission("v1", new RatingRejection("level", "Junior role")));
            });
        }

        @Test
        void rate_emptyArraysWithoutFindings_readsARatingOfNoRule() {
            RatingReply reply = rating("""
                    {"ratings": [{"vacancyId": "v1", "verdict": "rate", "plus": [], "minus": [], "summary": "Nothing applies"}]}""");

            assertThat(reply)
                    .isInstanceOfSatisfying(
                            RatingReply.Answered.class,
                            answered -> assertThat(answered.ratings())
                                    .containsExactly(new RatingSubmission(
                                            "v1",
                                            new RatingVerdict(List.of(), List.of(), List.of(), "Nothing applies"))));
        }

        @ParameterizedTest
        @ValueSource(strings = {"", "\"plus\": [], \"minus\": [], "})
        void rate_rejection_isTakenWithAndWithoutArrays(String arrays) {
            RatingReply reply = rating("{\"ratings\": [{\"vacancyId\": \"v2\", \"verdict\": \"reject\", " + arrays
                    + "\"reject\": {\"criterion\": \"level\", \"quote\": \"Junior role\"}}]}");

            assertThat(reply)
                    .isInstanceOfSatisfying(
                            RatingReply.Answered.class,
                            answered -> assertThat(answered.ratings())
                                    .containsExactly(
                                            new RatingSubmission("v2", new RatingRejection("level", "Junior role"))));
        }

        @ParameterizedTest
        @ValueSource(strings = {"", "placeholder", "n/a"})
        void rate_rejectionWithFillerSummary_isTaken(String summary) {
            RatingReply reply = rating("{\"ratings\": [{\"vacancyId\": \"v2\", \"verdict\": \"reject\", \"summary\": \""
                    + summary + "\", \"reject\": {\"criterion\": \"level\", \"quote\": \"Junior role\"}}]}");

            assertThat(reply)
                    .isInstanceOfSatisfying(
                            RatingReply.Answered.class,
                            answered -> assertThat(answered.ratings())
                                    .containsExactly(
                                            new RatingSubmission("v2", new RatingRejection("level", "Junior role"))));
        }

        @Test
        void rate_noToolCall_isMalformedWithText() {
            RatingReply reply = rating(null);

            assertThat(reply)
                    .isEqualTo(new RatingReply.Malformed(
                            "You ended your turn (end_turn) without calling the tool submit_rating",
                            USAGE,
                            "I think they all pass.",
                            "end_turn"));
        }
    }

    private static final CriteriaVersion NOTHING_MARKS = CriteriaFixture.create()
            .withHardRules(new Criteria.HardRule("level", "Level", "Junior, Mid", null, null))
            .firstVersion(Instant.parse("2026-01-01T00:00:00Z"));

    private List<String> offeredMarks(String list) {
        return client.request()
                .tool()
                .schema()
                .at("/properties/" + list + "/items/properties/marks/items/enum")
                .valueStream()
                .map(JsonNode::asString)
                .toList();
    }

    private static Batch withoutMarks(Batch batch) {
        return new Batch(
                batch.id(),
                batch.stage(),
                batch.leasedUntil(),
                NOTHING_MARKS,
                batch.vacancies(),
                batch.companies(),
                batch.places(),
                batch.located());
    }

    private void filterWithoutMarks() {
        FilterCall call = call(true, List.of());
        evaluation.filter(new FilterCall(
                call.target(), call.guide(), call.language(), withoutMarks(call.batch()), call.corrections()));
    }

    @Nested
    class OfferedMarks {

        @Test
        void filter_offersAsMarks_exactlyTheKeysTheServerTakes() {
            FilterReply reply = answering("""
                    {"verdicts": [{"vacancyId": "v1", "role": "R", "verdict": "pass",
                      "marks": ["role", "level", "language", "office", "client"]}], "places": []}""");

            assertThat(offeredMarks("verdicts")).containsExactly("language", "office", "client");
            assertThat(reply)
                    .isInstanceOfSatisfying(
                            FilterReply.Answered.class,
                            answered -> assertThat(answered.verdicts())
                                    .singleElement()
                                    .satisfies(submission -> assertThat(
                                                    submission.verdict().marks())
                                            .extracting(Criteria.Mark::key)
                                            .containsExactlyElementsOf(offeredMarks("verdicts"))));
        }

        @Test
        void filter_noRuleWithUnclear_offersNoMarks() {
            filterWithoutMarks();

            assertThat(Schemas.fieldsOf(client.request().tool().schema()))
                    .hasSize(Schemas.fieldsOf(Schemas.read("submit_filter")).size() - 1)
                    .doesNotContain(".verdicts[].marks");
        }

        @Test
        void filter_afterCriteriaWithoutMarks_offersThemAgain() {
            filterWithoutMarks();

            evaluation.filter(call(true, List.of()));

            assertThat(offeredMarks("verdicts")).containsExactly("language", "office", "client");
        }

        @Test
        void rate_offersAsMarks_exactlyTheKeysTheServerTakes() {
            RatingReply reply = rating("""
                    {"ratings": [{"vacancyId": "v1", "verdict": "rate", "plus": [1], "minus": [], "summary": "Payments in Java",
                      "marks": ["role", "level", "language", "office", "client"], "minusQuotes": []}]}""");

            assertThat(offeredMarks("ratings")).containsExactly("language", "office", "client");
            assertThat(reply)
                    .isInstanceOfSatisfying(
                            RatingReply.Answered.class,
                            answered -> assertThat(answered.ratings())
                                    .singleElement()
                                    .satisfies(submission -> assertThat(
                                                    submission.verdict().marks())
                                            .extracting(Criteria.Mark::key)
                                            .containsExactlyElementsOf(offeredMarks("ratings"))));
        }

        @Test
        void rate_noRuleWithUnclear_offersNoMarks() {
            evaluation.rate(new RatingCall(
                    RATING_CALL.target(),
                    RATING_CALL.guide(),
                    RATING_CALL.language(),
                    withoutMarks(RATING_CALL.batch()),
                    RATING_CALL.today(),
                    RATING_CALL.duplicates(),
                    RATING_CALL.corrections()));

            assertThat(Schemas.fieldsOf(client.request().tool().schema()))
                    .hasSize(Schemas.fieldsOf(Schemas.read("submit_rating")).size() - 1)
                    .doesNotContain(".ratings[].marks");
        }
    }

    @Nested
    class Brief {

        private static final Company.WebPage NEWS_PAGE = new Company.WebPage("https://example.com/news", "News");

        @Test
        void brief_sendsCompanyAloneAndAllowsThreeSearches() {
            evaluation.brief(BRIEF_CALL);

            ProviderRequest request = client.request();
            assertThat(request.system()).extracting(SystemBlock::text).containsExactly("Write a brief.");
            assertThat(request.turns())
                    .singleElement()
                    .satisfies(
                            turn -> assertThat(jsonAfterFirstLine(turn.text())).isEqualTo(JSON.readTree("""
                            {"name": "Example Post AG", "aliases": ["Example"], "city": "Bern"}""")));
            assertThat(request.webSearches()).isEqualTo(3);
            assertThat(request.tool().name()).isEqualTo("save_brief");
            assertThat(request.tool().forced()).isFalse();
            assertThat(request.tool().schema()).isEqualTo(Schemas.read("save_brief"));
        }

        @Test
        void brief_requestCarriesNeitherCriteriaNorTexts() {
            evaluation.brief(BRIEF_CALL);

            assertThat(client.request().toString())
                    .doesNotContain(VacancyFixture.TEXT)
                    .doesNotContain("Java, Spring, Kafka")
                    .doesNotContain("hardRules");
        }

        @Test
        void brief_blankRatingAndRedFlag_keepWhatIsStored() {
            BriefReply reply = brief("""
                    {"text": "Parcels.", "findings": {
                       "redFlags": [{"fact": "", "source": "", "date": ""}],
                       "rating": {"value": 0, "source": ""}}}""");

            assertThat(reply)
                    .isEqualTo(new BriefReply.Written(
                            new BriefUpdate(BriefUpdate.Kind.SHORT, "Parcels.", null, null, null), USAGE));
        }

        @Test
        void brief_findings_readAsShortBrief() {
            BriefReply reply = brief("""
                    {"text": "Example Post AG makes parcels (example.com, 2026-11).",
                     "findings": {"redFlags": [{"fact": "Layoffs", "source": "https://example.com/news", "date": "2026-10"}],
                       "rating": {"value": 3.9, "reviews": 120, "source": "kununu"}, "interviewStyle": "practical"}}""");

            assertThat(reply)
                    .isEqualTo(new BriefReply.Written(
                            new BriefUpdate(
                                    BriefUpdate.Kind.SHORT,
                                    "Example Post AG makes parcels (example.com, 2026-11).",
                                    List.of(new Company.RedFlag(
                                            "Layoffs", "https://example.com/news", YearMonth.of(2026, 10))),
                                    new Company.EmployerRating(3.9, 120, "kununu"),
                                    Company.InterviewStyle.PRACTICAL),
                            USAGE));
        }

        @Test
        void brief_withoutFindings_keepsStoredOnes() {
            BriefReply reply = brief("""
                    {"text": "Nothing found."}""");

            assertThat(reply)
                    .isEqualTo(new BriefReply.Written(
                            new BriefUpdate(BriefUpdate.Kind.SHORT, "Nothing found.", null, null, null), USAGE));
        }

        @Test
        void brief_monthNotLikeYearMonth_isNotWritten() {
            BriefReply reply = brief("""
                    {"text": "Layoffs.", "findings": {"redFlags": [{"fact": "Layoffs", "source": "x", "date": "October"}]}}""");

            assertThat(reply)
                    .isEqualTo(
                            new BriefReply.NotWritten("The month of a red flag is not like 2026-03: October", USAGE));
        }

        @Test
        void brief_textInAnotherLanguageThanTheUsers_isRefusedWithTheAnswer() {
            BriefReply reply = brief("""
                    {"text": "Example Post AG delivers parcels and runs the logistics for shops."}""");

            assertThat(reply)
                    .isEqualTo(new BriefReply.Refused(
                            "{\"text\":\"Example Post AG delivers parcels and runs the logistics for shops.\"}",
                            "The brief is not written in German, the user's language. Write its text and findings in "
                                    + "German, keeping the facts, sources and months; do not search again",
                            USAGE));
        }

        @ParameterizedTest
        @ValueSource(booleans = {true, false})
        void brief_correction_asksAgainWithTheRefusedAnswerAndNoWebSearch(boolean forced) {
            evaluation.brief(new BriefCall(
                    new ModelTarget(ProviderKind.ANTHROPIC, KEY, ModelTableFixture.SONNET, forced),
                    "Write a brief.",
                    MainLanguage.DE,
                    "Example Post AG",
                    List.of(),
                    null,
                    List.of(new ModelCorrection("{\"text\":\"Parcels.\"}", "not in German"))));

            ProviderRequest request = client.request();
            assertThat(request.webSearches()).isNull();
            assertThat(request.tool().forced()).isEqualTo(forced);
            assertThat(request.turns())
                    .extracting(ProviderTurn::role)
                    .containsExactly(ProviderTurn.Role.USER, ProviderTurn.Role.ASSISTANT, ProviderTurn.Role.USER);
            assertThat(request.turns().get(1).text()).isEqualTo("{\"text\":\"Parcels.\"}");
            assertThat(request.turns().get(2).text()).contains("not in German");
        }

        @Test
        void brief_searchGavePages_carriesThemWithTheBrief() {
            client.searched(NEWS_PAGE);

            BriefReply reply = brief("""
                    {"text": "Example Post AG liefert Pakete und betreibt die Logistik für Geschäfte."}""");

            assertThat(reply)
                    .isInstanceOfSatisfying(
                            BriefReply.Written.class,
                            written -> assertThat(written.brief().sources()).containsExactly(NEWS_PAGE));
        }

        @Test
        void brief_refusedAfterSearch_keepsItsPages() {
            client.searched(NEWS_PAGE);

            BriefReply reply = brief("""
                    {"text": "Example Post AG delivers parcels and runs the logistics for shops."}""");

            assertThat(reply)
                    .isInstanceOfSatisfying(
                            BriefReply.Refused.class,
                            refused -> assertThat(refused.sources()).containsExactly(NEWS_PAGE));
        }

        @Test
        void brief_noToolCall_isNotWritten() {
            BriefReply reply = brief(null);

            assertThat(reply)
                    .isEqualTo(new BriefReply.NotWritten(
                            "You ended your turn (end_turn) without calling the tool save_brief", USAGE));
        }

        @Test
        void searchesWeb_providerWithSearch_isTrue() {
            assertThat(evaluation.searchesWeb(ProviderKind.ANTHROPIC)).isTrue();
        }
    }

    @Nested
    class Translation {

        @Test
        void translate_sendsCachedGuideAndTextWithForcedTool() {
            evaluation.translate(TRANSLATION_CALL);

            ProviderRequest request = client.request();
            assertThat(request.system()).containsExactly(new SystemBlock("Translate.", true));
            assertThat(request.turns())
                    .singleElement()
                    .extracting(ProviderTurn::text)
                    .asString()
                    .contains("into the language ru")
                    .endsWith("\n\n" + VacancyFixture.TEXT);
            assertThat(request.webSearches()).isNull();
            assertThat(request.maxTokens()).isEqualTo(6_000);
            assertThat(request.tool().name()).isEqualTo("save_translation");
            assertThat(request.tool().forced()).isTrue();
            assertThat(request.tool().schema()).isEqualTo(Schemas.read("save_translation"));
        }

        @Test
        void translate_text_readAsTranslated() {
            TranslationReply reply = translation("""
                    {"sourceLanguage": "de", "text": "Мы строим платёжные системы."}""");

            assertThat(reply).isEqualTo(new TranslationReply.Translated("de", "Мы строим платёжные системы.", USAGE));
        }

        @Test
        void translate_withoutText_readAsInTargetLanguage() {
            TranslationReply reply = translation("""
                    {"sourceLanguage": "ru"}""");

            assertThat(reply).isEqualTo(new TranslationReply.Translated("ru", null, USAGE));
        }

        @Test
        void translate_blankLanguage_isNotTranslated() {
            TranslationReply reply = translation("""
                    {"sourceLanguage": " ", "text": "Text"}""");

            assertThat(reply).isEqualTo(new TranslationReply.NotTranslated("The field sourceLanguage is blank", USAGE));
        }

        @Test
        void translate_noToolCall_isNotTranslated() {
            TranslationReply reply = translation(null);

            assertThat(reply)
                    .isEqualTo(new TranslationReply.NotTranslated(
                            "You ended your turn (end_turn) without calling the tool save_translation", USAGE));
        }
    }
}
