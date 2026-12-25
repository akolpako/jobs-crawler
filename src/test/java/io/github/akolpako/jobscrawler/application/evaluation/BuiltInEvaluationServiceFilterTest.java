package io.github.akolpako.jobscrawler.application.evaluation;

import static io.github.akolpako.jobscrawler.application.fake.FakeEvaluationModel.answered;
import static io.github.akolpako.jobscrawler.application.fake.FakeEvaluationModel.answeredWithWrongPlaces;
import static io.github.akolpako.jobscrawler.application.fake.FakeEvaluationModel.malformed;
import static io.github.akolpako.jobscrawler.application.fake.FakeEvaluationModel.pass;
import static io.github.akolpako.jobscrawler.application.fake.FakeEvaluationModel.reject;
import static io.github.akolpako.jobscrawler.application.fake.FakeEvaluationModel.wrongRole;
import static io.github.akolpako.jobscrawler.application.fake.StoredVacancies.store;
import static io.github.akolpako.jobscrawler.domain.fixture.ModelRefFixture.anthropic;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.tuple;

import io.github.akolpako.jobscrawler.adapter.out.model.ReadVerdicts;
import io.github.akolpako.jobscrawler.application.fake.FakeEvaluationModel;
import io.github.akolpako.jobscrawler.application.port.in.evaluation.Batch;
import io.github.akolpako.jobscrawler.application.port.in.evaluation.EvaluationStage;
import io.github.akolpako.jobscrawler.application.port.in.evaluation.FilterSubmission;
import io.github.akolpako.jobscrawler.application.port.in.evaluation.RatingSubmission;
import io.github.akolpako.jobscrawler.application.port.in.evaluation.SkippedVacancy;
import io.github.akolpako.jobscrawler.application.port.in.place.PlaceAnswer;
import io.github.akolpako.jobscrawler.application.port.in.place.SpellingAnswer;
import io.github.akolpako.jobscrawler.application.port.in.vacancy.UnknownVacancyException;
import io.github.akolpako.jobscrawler.application.port.out.evaluation.FilterCall;
import io.github.akolpako.jobscrawler.application.port.out.evaluation.FilterReply;
import io.github.akolpako.jobscrawler.application.port.out.evaluation.InvalidPart;
import io.github.akolpako.jobscrawler.application.port.out.evaluation.ModelCorrection;
import io.github.akolpako.jobscrawler.application.port.out.evaluation.ModelTarget;
import io.github.akolpako.jobscrawler.application.port.out.evaluation.PlacesOutcome;
import io.github.akolpako.jobscrawler.application.port.out.evaluation.RatingCall;
import io.github.akolpako.jobscrawler.application.port.out.evaluation.RatingReply;
import io.github.akolpako.jobscrawler.application.port.out.model.CallCancel;
import io.github.akolpako.jobscrawler.application.port.out.model.ProviderFailure;
import io.github.akolpako.jobscrawler.application.port.out.shared.Paging;
import io.github.akolpako.jobscrawler.domain.assertion.RunAssert;
import io.github.akolpako.jobscrawler.domain.assertion.VacancyAssert;
import io.github.akolpako.jobscrawler.domain.evaluation.Criteria;
import io.github.akolpako.jobscrawler.domain.evaluation.RatingRejection;
import io.github.akolpako.jobscrawler.domain.evaluation.RatingVerdict;
import io.github.akolpako.jobscrawler.domain.fixture.AiSettingsFixture;
import io.github.akolpako.jobscrawler.domain.fixture.CriteriaFixture;
import io.github.akolpako.jobscrawler.domain.fixture.Journey;
import io.github.akolpako.jobscrawler.domain.fixture.ModelKeyFixture;
import io.github.akolpako.jobscrawler.domain.fixture.ModelTableFixture;
import io.github.akolpako.jobscrawler.domain.fixture.OfferedModelFixture;
import io.github.akolpako.jobscrawler.domain.fixture.PlaceAliasFixture;
import io.github.akolpako.jobscrawler.domain.fixture.PlaceFixture;
import io.github.akolpako.jobscrawler.domain.fixture.VacancyFixture;
import io.github.akolpako.jobscrawler.domain.model.Effort;
import io.github.akolpako.jobscrawler.domain.model.ModelTier;
import io.github.akolpako.jobscrawler.domain.model.ProviderKind;
import io.github.akolpako.jobscrawler.domain.model.TokenUsage;
import io.github.akolpako.jobscrawler.domain.place.AliasState;
import io.github.akolpako.jobscrawler.domain.place.Place;
import io.github.akolpako.jobscrawler.domain.place.PlaceAlias;
import io.github.akolpako.jobscrawler.domain.place.PlaceKind;
import io.github.akolpako.jobscrawler.domain.place.PlaceStep;
import io.github.akolpako.jobscrawler.domain.run.BuiltInCounters;
import io.github.akolpako.jobscrawler.domain.run.ModelUsage;
import io.github.akolpako.jobscrawler.domain.run.RefusedVacancy;
import io.github.akolpako.jobscrawler.domain.run.Run;
import io.github.akolpako.jobscrawler.domain.run.RunCounters;
import io.github.akolpako.jobscrawler.domain.run.RunMark;
import io.github.akolpako.jobscrawler.domain.run.RunStage;
import io.github.akolpako.jobscrawler.domain.run.RunStatus;
import io.github.akolpako.jobscrawler.domain.run.StopReason;
import io.github.akolpako.jobscrawler.domain.shared.Actor;
import io.github.akolpako.jobscrawler.domain.shared.IllegalTransitionException;
import io.github.akolpako.jobscrawler.domain.vacancy.Vacancy;
import io.github.akolpako.jobscrawler.domain.vacancy.VacancyStatus;
import java.math.BigDecimal;
import java.time.Duration;
import java.util.List;
import java.util.Objects;
import java.util.function.Function;
import java.util.stream.IntStream;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;

class BuiltInEvaluationServiceFilterTest extends BuiltInHarness {

    private static final String AGENT_MODEL = "claude-code-agent";
    private static final TokenUsage TWO_CALLS = FakeEvaluationModel.USAGE.plus(FakeEvaluationModel.USAGE);
    private static final TokenUsage THREE_CALLS = TWO_CALLS.plus(FakeEvaluationModel.USAGE);
    private static final TokenUsage FOUR_CALLS = THREE_CALLS.plus(FakeEvaluationModel.USAGE);
    private static final BigDecimal HAIKU_CALL = new BigDecimal("0.0002");
    private static final ModelUsage SONNET_RATING =
            new ModelUsage(anthropic(ModelTableFixture.SONNET), FakeEvaluationModel.USAGE, new BigDecimal("0.004"));
    private static final TokenUsage EXPENSIVE = new TokenUsage(100_000, 0, 0, 0, 0);
    private static final TokenUsage NINE_TENTHS_OF_A_CENT_ON_HAIKU = new TokenUsage(90_000, 0, 0, 0, 0);

    private Vacancy fetched() {
        return store(vacancies, journeys.discovered(NOW).fetched());
    }

    private void fetched(int count) {
        IntStream.range(0, count).forEach(i -> fetched());
    }

    private static Function<FilterCall, FilterReply> rejectingFirst(String rule) {
        return call -> answered(List.of(reject(call.batch().vacancies().getFirst(), rule)), List.of());
    }

    private static FilterReply wrongRoleOfFirstPassOfRest(FilterCall call) {
        List<Vacancy> batch = call.batch().vacancies();
        return answered(
                IntStream.range(0, batch.size())
                        .mapToObj(i -> i == 0 ? wrongRole(batch.get(i)) : pass(batch.get(i)))
                        .toList(),
                List.of());
    }

    private static final SpellingAnswer BERN_IN_UNKNOWN_PLACE =
            new SpellingAnswer("bern", new PlaceAnswer.Located(List.of(List.of(PlaceStep.known("place-unknown")))));

    private static FilterReply wrongRolesWithUnknownPlace(FilterCall call) {
        return answered(
                call.batch().vacancies().stream()
                        .map(FakeEvaluationModel::wrongRole)
                        .toList(),
                List.of(BERN_IN_UNKNOWN_PLACE));
    }

    private static final List<InvalidPart> BERN_NOT_IN_SHAPE = List.of(new InvalidPart("bern", "Place bern: wrong"));

    private void bernWaits() {
        places.insertAlias(PlaceAliasFixture.create().unsaved().withRaw("Bern").build());
    }

    private boolean bernFree() {
        return places.findAlias("bern").orElseThrow().free(clock.instant());
    }

    private static FilterReply costly(FilterCall call) {
        return new FilterReply.Answered(
                call.batch().vacancies().stream().map(FakeEvaluationModel::pass).toList(),
                List.of(),
                EXPENSIVE,
                "answer");
    }

    private static String verdictMissing(Vacancy vacancy) {
        return "Vacancy " + vacancy.id() + ": The field verdict is missing";
    }

    private static FilterReply verdictMissingFor(Vacancy invalid, FilterCall call) {
        return answered(
                call.batch().vacancies().stream()
                        .filter(vacancy -> !vacancy.id().equals(invalid.id()))
                        .map(FakeEvaluationModel::pass)
                        .toList(),
                List.of(),
                List.of(new InvalidPart(invalid.id(), verdictMissing(invalid))));
    }

    private Run step(RunStage stage) {
        return runs.findLatest(stage).orElseThrow();
    }

    private Run step(RunStage stage, @Nullable String builtInRunId) {
        return runs.findRecent(stage, new Paging(0, 10)).items().stream()
                .filter(record -> Objects.equals(record.builtInRunId(), builtInRunId))
                .findFirst()
                .orElseThrow();
    }

    @Nested
    class Filters {

        @Test
        void run_verdictsAndPlaces_storesThemAndEndsDone() {
            Vacancy second = fetched();
            places.insertAlias(
                    PlaceAliasFixture.create().unsaved().withRaw("Bern").build());
            model.then(call -> answered(
                    List.of(pass(first), reject(second, "level")),
                    List.of(new SpellingAnswer("bern", new PlaceAnswer.Unsure()))));

            Run run = startedAndRun();

            RunAssert.assertThat(run)
                    .isOk()
                    .hasStopReason(StopReason.DONE)
                    .hasCounters(RunCounters.evaluation(3, 3, null))
                    .hasStepCounters(new BuiltInCounters(1, 1, 1, 1, 0, 0, 0, 1, 0, 1))
                    .hasRefused();
            VacancyAssert.assertThat(vacancies.get(first)).hasStatus(VacancyStatus.NEW);
            VacancyAssert.assertThat(vacancies.get(second)).hasStatus(VacancyStatus.FILTERED);
            RunAssert.assertThat(step(RunStage.FILTER, run.id())).hasCounters(RunCounters.evaluation(2, 2, 1));
        }

        @Test
        void run_placeAnswerAndRejectByCityInAllowedCountry_passesFlagged() {
            criteria.insert(Journey.CRITERIA.next(
                    CriteriaFixture.create().withCountryRule("CH").build(), NOW));
            places.insertAlias(
                    PlaceAliasFixture.create().unsaved().withRaw("Köniz").build());
            Vacancy inKoniz = store(
                    vacancies,
                    VacancyFixture.create()
                            .withId("vacancy-koniz")
                            .withCity("Köniz")
                            .fetched());
            model.then(call -> answered(
                    List.of(pass(first), reject(inKoniz, "country", "Köniz")),
                    List.of(new SpellingAnswer(
                            "koniz",
                            new PlaceAnswer.Located(List.of(List.of(
                                    PlaceStep.country("CH"),
                                    PlaceStep.region("CH-BE", "Bern"),
                                    PlaceStep.city("Köniz"))))))));

            startedAndRun();

            VacancyAssert.assertThat(vacancies.get(inKoniz))
                    .hasStatus(VacancyStatus.NEW)
                    .evaluation()
                    .hasFlags("place_in_allowed_country");
        }

        @Test
        void run_rejectByACityThatGetsNoPlace_passesFlagged() {
            criteria.insert(Journey.CRITERIA.next(
                    CriteriaFixture.create().withCountryRule("CH").build(), NOW));
            places.insertAlias(PlaceAliasFixture.create()
                    .unsaved()
                    .withRaw("Opportunity")
                    .noPlace()
                    .build());
            Vacancy undecided = store(
                    vacancies,
                    VacancyFixture.create()
                            .withId("vacancy-opportunity")
                            .withCity("Opportunity")
                            .fetched());
            model.then(call -> answered(List.of(pass(first), reject(undecided, "country", "Opportunity")), List.of()));

            startedAndRun();

            VacancyAssert.assertThat(vacancies.get(undecided))
                    .hasStatus(VacancyStatus.NEW)
                    .evaluation()
                    .hasFlags("quote_not_found");
        }

        @Test
        void run_call_carriesGuideBatchAndSmallModel() {
            startedAndRun();

            FilterCall call = model.calls().getFirst();
            assertThat(call.guide()).isEqualTo(new EvaluationGuides().guide(EvaluationStage.FILTER));
            assertThat(call.target())
                    .usingRecursiveComparison()
                    .ignoringFields("cancel")
                    .isEqualTo(new ModelTarget(
                            ProviderKind.ANTHROPIC,
                            ModelKeyFixture.create().build().access(),
                            ModelTableFixture.HAIKU,
                            Effort.MEDIUM,
                            true,
                            false,
                            CallCancel.NEVER));
            assertThat(call.batch().criteria()).isEqualTo(Journey.CRITERIA);
            assertThat(call.corrections()).isEmpty();
        }

        @Test
        void run_call_recordsUsageWithCost() {
            RunAssert.assertThat(startedAndRun())
                    .hasUsage(
                            new ModelUsage(anthropic(ModelTableFixture.HAIKU), TWO_CALLS, HAIKU_CALL.add(HAIKU_CALL)),
                            SONNET_RATING);
        }

        @Test
        void run_moreThanBatchWaits_takesBatchesOfTen() {
            fetched(11);

            startedAndRun();

            assertThat(model.batches()).extracting(List::size).containsExactly(10, 2);
        }

        @Test
        void run_filterStage_closesWithoutLeaseExpired() {
            startedAndRun();

            assertThat(runs.findLatest(RunStage.FILTER))
                    .get(RunAssert.RUN)
                    .isOk()
                    .hasModel(ModelTableFixture.HAIKU);
        }
    }

    @Nested
    class Steps {

        private FilterReply agentFiltersTwoMeanwhile(FilterCall call) {
            Batch batch =
                    agent().nextBatch(EvaluationStage.FILTER, 2, AGENT_MODEL).orElseThrow();
            agent().submitFilter(
                            batch.id(),
                            batch.vacancies().stream().map(taken -> pass(taken)).toList(),
                            List.of());
            return FakeEvaluationModel.passingAll(call);
        }

        @Test
        void run_agentFiltersMeanwhile_eachCountsInItsOwnRecord() {
            fetched(3);
            settings.save(AiSettingsFixture.create().withLimits(2, "2.00").build());
            model.then(this::agentFiltersTwoMeanwhile);

            Run run = startedAndRun();

            RunAssert.assertThat(step(RunStage.FILTER, run.id())).hasCounters(RunCounters.evaluation(2, 2, 0));
            RunAssert.assertThat(step(RunStage.FILTER, null))
                    .hasCounters(RunCounters.evaluation(2, 2, 0))
                    .hasModel(AGENT_MODEL);
        }

        @Test
        void run_stepRecords_belongToRun() {
            Run run = startedAndRun();

            RunAssert.assertThat(step(RunStage.FILTER)).hasBuiltInRunId(run.id());
            RunAssert.assertThat(step(RunStage.RATING)).hasBuiltInRunId(run.id());
        }

        @Test
        void agent_batch_opensStepOfItsOwn() {
            agent().nextBatch(EvaluationStage.FILTER, 10, null).orElseThrow();

            RunAssert.assertThat(step(RunStage.FILTER)).hasBuiltInRunId(null);
        }

        @Test
        void run_stoppedWithVacanciesWaiting_closesItsFilterStep() {
            fetched(15);
            model.then(call -> {
                service.stop(runs.findLatest(RunStage.EVALUATE).orElseThrow().id());
                return FakeEvaluationModel.passingAll(call);
            });

            Run run = startedAndRun();

            RunAssert.assertThat(step(RunStage.FILTER))
                    .isOk()
                    .hasBuiltInRunId(run.id())
                    .hasFinishedAt(run.finishedAt().orElseThrow());
        }

        @Test
        void run_vacancyLimitWithVacanciesWaiting_closesItsFilterStep() {
            fetched(5);
            settings.save(AiSettingsFixture.create().withLimits(2, "2.00").build());

            startedAndRun();

            RunAssert.assertThat(step(RunStage.FILTER)).isOk();
        }

        @Test
        void run_keyRejected_failsItsFilterStep() {
            fetched(15);
            model.then(FakeEvaluationModel::passingAll);
            model.thenFails(ProviderFailure.KEY_REJECTED);

            Run run = startedAndRun();

            RunAssert.assertThat(step(RunStage.FILTER))
                    .hasFailedWith("The built-in evaluation run " + run.id() + " failed");
        }

        @Test
        void run_stepOfAgentStillGoing_isLeftToAgent() {
            fetched(15);
            agent().nextBatch(EvaluationStage.FILTER, 1, null).orElseThrow();

            startedAndRun();

            RunAssert.assertThat(step(RunStage.FILTER, null)).hasStatus(RunStatus.RUNNING);
        }

        @Test
        void run_recordOfAgentOpen_keepsCountsAndModelOfAgent() {
            fetched(3);
            Batch batch =
                    agent().nextBatch(EvaluationStage.FILTER, 2, AGENT_MODEL).orElseThrow();
            agent().submitFilter(
                            batch.id(),
                            batch.vacancies().stream().map(taken -> pass(taken)).toList(),
                            List.of());

            Run run = startedAndRun();

            RunAssert.assertThat(step(RunStage.FILTER, null))
                    .isOk()
                    .hasCounters(RunCounters.evaluation(2, 2, 0))
                    .hasModel(AGENT_MODEL);
            RunAssert.assertThat(step(RunStage.FILTER, run.id())).isOk().hasCounters(RunCounters.evaluation(2, 2, 0));
            RunAssert.assertThat(run).hasStepCounters(new BuiltInCounters(2, 0, 0, 4, 0, 0, 0, 4, 0, 2));
        }

        @Test
        void run_verdicts_historyNamesBuiltIn() {
            Vacancy second = fetched();
            model.then(call -> answered(List.of(pass(first), reject(second, "level")), List.of()));

            startedAndRun();

            VacancyAssert.assertThat(vacancies.get(first))
                    .hasLastChange(NOW, VacancyStatus.PASSED, VacancyStatus.NEW, Actor.BUILT_IN);
            VacancyAssert.assertThat(vacancies.get(second))
                    .hasLastChange(
                            NOW, VacancyStatus.FETCHED, VacancyStatus.FILTERED, Actor.BUILT_IN, List.of("level"));
        }
    }

    @Nested
    class Corrections {

        @Test
        void run_serverRefusesFirstAnswer_handsRefusalBackAndStoresSecond() {
            model.then(call -> answered(List.of(wrongRole(first)), List.of()));

            Run run = startedAndRun();

            assertThat(model.calls()).hasSize(2);
            assertThat(model.calls().get(1).corrections())
                    .singleElement()
                    .extracting(ModelCorrection::problem)
                    .asString()
                    .startsWith("Vacancy " + first.id() + ":");
            VacancyAssert.assertThat(vacancies.get(first)).hasStatus(VacancyStatus.NEW);
            RunAssert.assertThat(run)
                    .hasRefused()
                    .hasUsage(
                            new ModelUsage(
                                    anthropic(ModelTableFixture.HAIKU),
                                    THREE_CALLS,
                                    HAIKU_CALL.multiply(BigDecimal.valueOf(3))),
                            SONNET_RATING);
        }

        @Test
        void run_malformedAnswer_handsProblemBack() {
            model.then(call -> malformed("The field verdict is missing"));

            startedAndRun();

            assertThat(model.calls().get(1).corrections())
                    .containsExactly(
                            new ModelCorrection("a text without the tool call", "The field verdict is missing"));
            VacancyAssert.assertThat(vacancies.get(first)).hasStatus(VacancyStatus.NEW);
        }

        @Test
        void run_verdictMissing_asksForIt() {
            Vacancy second = fetched();
            model.then(call -> answered(List.of(pass(first)), List.of()));

            startedAndRun();

            assertThat(model.calls().get(1).corrections())
                    .singleElement()
                    .extracting(ModelCorrection::problem)
                    .isEqualTo("Give one verdict for every vacancy of the batch; missing: [" + second.id() + "]");
        }

        @Test
        void run_oneBadAmongGood_storesGoodBeforeTheCorrection() {
            Vacancy second = fetched();
            model.then(call -> answered(List.of(wrongRole(first), pass(second)), List.of()))
                    .then(call -> {
                        VacancyAssert.assertThat(vacancies.get(second)).hasStatus(VacancyStatus.PASSED);
                        return answered(List.of(pass(first)), List.of());
                    });

            Run run = startedAndRun();

            assertThat(model.calls()).hasSize(2);
            assertThat(model.calls().get(1).corrections())
                    .extracting(ModelCorrection::only)
                    .containsExactly("the vacancies [" + first.id() + "]");
            VacancyAssert.assertThat(vacancies.get(first)).hasStatus(VacancyStatus.NEW);
            VacancyAssert.assertThat(vacancies.get(second)).hasStatus(VacancyStatus.NEW);
            RunAssert.assertThat(run).hasRefused().hasErrors();
        }

        @Test
        void run_storedVacancyJudgedOtherwiseInCorrection_keepsFirstVerdict() {
            Vacancy second = fetched();
            model.then(call -> answered(List.of(wrongRole(first), pass(second)), List.of()))
                    .then(call -> answered(List.of(pass(first), reject(second, "level")), List.of()));

            startedAndRun();

            VacancyAssert.assertThat(vacancies.get(second)).hasStatus(VacancyStatus.NEW);
        }

        @Test
        void run_twoVerdictsRefused_firstCorrectionNamesBoth() {
            Vacancy second = fetched();
            model.then(call -> answered(List.of(wrongRole(first), wrongRole(second)), List.of()));

            startedAndRun();

            assertThat(model.calls().get(1).corrections()).singleElement().satisfies(correction -> {
                assertThat(correction.problem())
                        .contains("Vacancy " + first.id() + ":")
                        .contains("Vacancy " + second.id() + ":");
                assertThat(correction.only()).isNull();
            });
        }

        @Test
        void run_verdictOnUnknownVacancy_asksForTheMissingOneAndNamesIt() {
            model.then(call -> answered(
                    List.of(new FilterSubmission(
                            "vacancy-unknown", first.role(), pass(first).verdict())),
                    List.of()));

            startedAndRun();

            assertThat(model.calls().get(1).corrections())
                    .extracting(ModelCorrection::problem)
                    .containsExactly("Give one verdict for every vacancy of the batch; missing: [" + first.id()
                            + "]\nNot vacancies of this batch: [vacancy-unknown]");
        }

        @Test
        void run_markWithoutUnclearAndLongOther_passesWithoutCorrection() {
            model.then(call -> ReadVerdicts.read(call, """
                    {"verdicts": [{"vacancyId": "%s", "role": "%s", "verdict": "pass", "marks": ["level"],
                      "other": "Start date and contract unclear"}], "places": []}""".formatted(first.id(), first.role())));

            Run run = startedAndRun();

            assertThat(model.calls()).hasSize(1);
            VacancyAssert.assertThat(vacancies.get(first)).hasStatus(VacancyStatus.NEW);
            assertThat(vacancies.get(first).evaluation().marks())
                    .containsExactly(new Criteria.Mark(Criteria.OTHER, "Start date and contract unclear"));
            RunAssert.assertThat(run).hasRefused().hasErrors();
        }

        @Test
        void run_wrongPlaceAmongGoodVerdicts_storesVerdictsAndAsksForThePlaceAlone() {
            bernWaits();
            model.then(call -> answeredWithWrongPlaces(List.of(pass(first)), BERN_NOT_IN_SHAPE))
                    .then(call -> answered(List.of(), List.of(new SpellingAnswer("bern", new PlaceAnswer.Unsure()))));

            Run run = startedAndRun();

            assertThat(model.calls()).hasSize(2);
            assertThat(model.calls().get(1).corrections())
                    .containsExactly(new ModelCorrection("answer 1", "Place bern: wrong", "the places [bern]"));
            RunAssert.assertThat(run).hasStepCounters(new BuiltInCounters(1, 0, 1, 1, 0, 0, 0, 1, 0, 1));
        }

        @Test
        void run_wrongAnswerOnPlaceOutsideTheBatch_asksNothingAgain() {
            model.then(call -> answeredWithWrongPlaces(List.of(pass(first)), BERN_NOT_IN_SHAPE));

            startedAndRun();

            assertThat(model.calls()).hasSize(1);
        }

        @Test
        void run_placeAlwaysNotInShape_endsWithoutAskingForever() {
            bernWaits();
            model.always(call -> answeredWithWrongPlaces(
                    call.batch().vacancies().stream()
                            .map(FakeEvaluationModel::pass)
                            .toList(),
                    BERN_NOT_IN_SHAPE));

            Run run = startedAndRun();

            assertThat(model.calls()).hasSize(3);
            assertThat(bernFree()).isTrue();
            RunAssert.assertThat(run).hasStopReason(StopReason.DONE).hasRefused();
        }
    }

    @Nested
    @ExtendWith(OutputCaptureExtension.class)
    class PlaceUnderVacancyId {

        private static final SpellingAnswer UNSURE_ON_BERN = new SpellingAnswer("bern", new PlaceAnswer.Unsure());

        private String bernUnanswered() {
            return "Place bern: no answer under its key from places[].key; the answers under [" + first.id()
                    + "] are not places of this batch";
        }

        private FilterReply passesWithBernUnderFirst(FilterCall call) {
            return answered(
                    call.batch().vacancies().stream()
                            .map(FakeEvaluationModel::pass)
                            .toList(),
                    List.of(new SpellingAnswer(Objects.requireNonNull(first.id()), new PlaceAnswer.Unsure())));
        }

        @BeforeEach
        void bernWaitsForTheRun() {
            bernWaits();
        }

        @Test
        void run_placeAnsweredUnderVacancyId_asksForThePlaceAgainNamingThatId() {
            model.then(this::passesWithBernUnderFirst).then(call -> answered(List.of(), List.of(UNSURE_ON_BERN)));

            startedAndRun();

            assertThat(model.calls().get(1).corrections())
                    .containsExactly(new ModelCorrection("answer 1", bernUnanswered(), "the places [bern]"));
            assertThat(places.findAlias("bern").orElseThrow().state()).isEqualTo(new AliasState.Unsure());
        }

        @Test
        void run_placeAnsweredUnderVacancyId_isWrongInTheCallOfTheRun() {
            model.then(this::passesWithBernUnderFirst).then(call -> answered(List.of(), List.of(UNSURE_ON_BERN)));

            startedAndRun();

            assertThat(modelCalls.calls().getFirst().outcome().places())
                    .isEqualTo(new PlacesOutcome(1, 0, List.of(new InvalidPart("bern", bernUnanswered()))));
        }

        @Test
        void run_placeAnsweredUnderVacancyId_isLogged(CapturedOutput output) {
            model.then(this::passesWithBernUnderFirst).then(call -> answered(List.of(), List.of(UNSURE_ON_BERN)));

            startedAndRun();

            assertThat(output.getOut())
                    .contains("names places under [" + first.id() + "], which are not places of the batch");
        }

        @Test
        void run_placeAlwaysUnderVacancyId_isFreedAtOnceAndNotAskedAgain() {
            model.always(this::passesWithBernUnderFirst);

            Run run = startedAndRun();

            assertThat(model.calls()).hasSize(3);
            assertThat(bernFree()).isTrue();
            RunAssert.assertThat(run).hasStopReason(StopReason.DONE);
        }
    }

    @Nested
    class CountryForACity {

        private static final String REASON = """
                Place balzers: "Balzers" names more than a country, so the country CH alone is not its place. Answer \
                the place itself, as a path from its own country down: [{kind: country, code}, {kind: region, code, \
                name}, {kind: city, name}]. Its country may be another than CH. Words about remote work or several places beside a \
                country do not stand in its way. If you are not sure where it is, \
                answer unsure: true.""";
        private static final SpellingAnswer BALZERS_IN_LIECHTENSTEIN = located(
                "balzers", PlaceStep.country("LI"), PlaceStep.region("LI-01", "Balzers"), PlaceStep.city("Balzers"));
        private static final SpellingAnswer BERN_IN_SWITZERLAND =
                located("bern", PlaceStep.country("CH"), PlaceStep.region("CH-BE", "Bern"), PlaceStep.city("Bern"));

        private Vacancy abroad;

        private static SpellingAnswer located(String key, PlaceStep... path) {
            return new SpellingAnswer(key, new PlaceAnswer.Located(List.of(List.of(path))));
        }

        private static SpellingAnswer inSwitzerland(String key) {
            return located(key, PlaceStep.country("CH"));
        }

        private static FilterReply passing(FilterCall call, SpellingAnswer... answers) {
            return answered(
                    call.batch().vacancies().stream()
                            .map(FakeEvaluationModel::pass)
                            .toList(),
                    List.of(answers));
        }

        private RatingReply rejectingAbroad(RatingCall call) {
            return FakeEvaluationModel.rated(call.batch().vacancies().stream()
                    .map(this::ratedOrRejectedAbroad)
                    .toList());
        }

        private RatingSubmission ratedOrRejectedAbroad(Vacancy vacancy) {
            String id = Objects.requireNonNull(vacancy.id());
            return id.equals(abroad.id())
                    ? new RatingSubmission(id, new RatingRejection("country", "Balzers"))
                    : new RatingSubmission(id, new RatingVerdict(List.of(1), List.of(), List.of(), "Fits"));
        }

        private FilterReply countryAfterTheUserMarked(FilterCall call) {
            PlaceAlias balzers = places.getAlias("balzers");
            places.updateAlias(balzers.marked(new AliasState.Remote(), Actor.USER, NOW));
            return passing(call, inSwitzerland("balzers"));
        }

        @BeforeEach
        void onlySwitzerlandIsKnown() {
            criteria.insert(Journey.CRITERIA.next(
                    CriteriaFixture.create().withCountryRule("CH").build(), NOW));
            places.insert(PlaceFixture.country().unsaved().build());
            places.insertAlias(
                    PlaceAliasFixture.create().unsaved().withRaw("Balzers").build());
            abroad = store(
                    vacancies,
                    VacancyFixture.create()
                            .withId("vacancy-balzers")
                            .withCity("Balzers")
                            .fetched());
        }

        @Test
        void run_countryThenTheCity_storesTheCityAfterOneCorrection() {
            model.then(call -> passing(call, inSwitzerland("balzers")))
                    .then(call -> answered(List.of(), List.of(BALZERS_IN_LIECHTENSTEIN)));

            startedAndRun();

            assertThat(model.calls()).hasSize(2);
            assertThat(model.calls().getLast().corrections())
                    .containsExactly(new ModelCorrection("answer 2", REASON, "the places [balzers]"));
            assertThat(places.getAlias("balzers").state().placeIds())
                    .singleElement()
                    .satisfies(id -> assertThat(places.findById(id))
                            .get()
                            .extracting(Place::name, Place::kind)
                            .containsExactly("Balzers", PlaceKind.CITY));
        }

        @Test
        void run_countryThenTheCity_firstCallShowsThePlaceWrong() {
            model.then(call -> passing(call, inSwitzerland("balzers")))
                    .then(call -> answered(List.of(), List.of(BALZERS_IN_LIECHTENSTEIN)));

            startedAndRun();

            assertThat(modelCalls.calls().getFirst().outcome().places())
                    .isEqualTo(new PlacesOutcome(1, 1, List.of(new InvalidPart("balzers", REASON))));
        }

        @Test
        @ExtendWith(OutputCaptureExtension.class)
        void run_countryForACity_logsTheReason(CapturedOutput output) {
            model.then(call -> passing(call, inSwitzerland("balzers")))
                    .then(call -> answered(List.of(), List.of(BALZERS_IN_LIECHTENSTEIN)));

            startedAndRun();

            assertThat(output.getOut())
                    .contains("The server refused places of the model's answer on batch")
                    .contains("so the country CH alone is not its place");
        }

        @Test
        void run_alwaysTheCountry_storesTheVerdictsAndLeavesTheSpellingWaiting() {
            model.always(call -> passing(call, inSwitzerland("balzers")));

            Run run = startedAndRun();

            assertThat(model.calls()).hasSize(3);
            assertThat(places.getAlias("balzers"))
                    .extracting(PlaceAlias::state, alias -> alias.free(clock.instant()))
                    .containsExactly(new AliasState.Pending(), true);
            VacancyAssert.assertThat(vacancies.get(abroad))
                    .hasStatus(VacancyStatus.NEW)
                    .hasPlaces();
            RunAssert.assertThat(run).hasStopReason(StopReason.DONE);
        }

        @Test
        void run_alwaysTheCountry_nextRunAsksAgain() {
            model.always(call -> passing(call, inSwitzerland("balzers")));
            startedAndRun();
            fetched();

            startedAndRun();

            assertThat(model.calls().get(3).batch().places().spellings())
                    .singleElement()
                    .extracting(task -> task.spelling().key())
                    .isEqualTo("balzers");
        }

        @Test
        void run_storedPlaceGivenItsCountryInTheCorrection_keepsTheFirstAnswer() {
            bernWaits();
            model.then(call -> passing(call, BERN_IN_SWITZERLAND, inSwitzerland("balzers")))
                    .then(call -> answered(List.of(), List.of(inSwitzerland("bern"), BALZERS_IN_LIECHTENSTEIN)));

            startedAndRun();

            assertThat(model.calls()).hasSize(2);
            assertThat(places.getAlias("bern").state().placeIds())
                    .singleElement()
                    .satisfies(id -> assertThat(places.findById(id))
                            .get()
                            .extracting(Place::kind)
                            .isEqualTo(PlaceKind.CITY));
        }

        @Test
        void run_userMarksTheSpellingMeanwhile_isNotAskedAgain() {
            model.then(this::countryAfterTheUserMarked);

            startedAndRun();

            assertThat(model.calls()).hasSize(1);
            assertThat(places.getAlias("balzers").by()).isEqualTo(Actor.USER);
        }

        @Test
        void run_cityAbroadRejectedByCountryAtTheRating_isFiltered() {
            model.then(call -> passing(call, inSwitzerland("balzers")))
                    .then(call -> answered(List.of(), List.of(BALZERS_IN_LIECHTENSTEIN)))
                    .thenRates(this::rejectingAbroad);

            startedAndRun();

            VacancyAssert.assertThat(vacancies.get(abroad)).hasStatus(VacancyStatus.FILTERED);
        }
    }

    @Nested
    class Hopeless {

        private Run hopelessRun() {
            fetched();
            model.always(BuiltInEvaluationServiceFilterTest::wrongRoleOfFirstPassOfRest);
            return startedAndRun();
        }

        @Test
        void run_refusedAfterTwoCorrections_storesOthersOneByOne() {
            Run run = hopelessRun();

            assertThat(model.calls()).hasSize(3);
            RunAssert.assertThat(run)
                    .hasStatus(RunStatus.OK)
                    .hasStopReason(StopReason.DONE)
                    .hasStepCounters(new BuiltInCounters(1, 0, 0, 1, 0, 0, 0, 1, 0, 1))
                    .hasUsage(
                            new ModelUsage(
                                    anthropic(ModelTableFixture.HAIKU),
                                    FOUR_CALLS,
                                    HAIKU_CALL.multiply(BigDecimal.valueOf(4))),
                            SONNET_RATING);
        }

        @Test
        void run_refusedVacancy_isRecordedWithRefusal() {
            Run run = hopelessRun();
            String id = model.calls().getFirst().batch().vacancies().getFirst().id();

            assertThat(run.builtIn().orElseThrow().refused()).singleElement().satisfies(refused -> {
                assertThat(refused.vacancyId()).isEqualTo(id);
                assertThat(refused.stage()).isEqualTo(RunStage.FILTER);
                assertThat(refused.criteriaVersion()).isEqualTo(Journey.CRITERIA.version());
                assertThat(refused.reason()).startsWith("Vacancy " + id + ":");
            });
            assertThat(run.errors()).singleElement().asString().startsWith("Vacancy " + id + ":");
        }

        @Test
        void run_placeAnswerAlwaysRefused_isPassedOverUntilTheNextRun() {
            fetched(10);
            bernWaits();
            model.always(BuiltInEvaluationServiceFilterTest::wrongRolesWithUnknownPlace);

            startedAndRun();

            assertThat(model.calls())
                    .extracting(call -> call.batch().places().spellings().size())
                    .containsExactly(1, 1, 1, 0, 0, 0);
        }

        @Test
        void run_refusedVacancy_goesBackToQueueAtOnce() {
            hopelessRun();
            String id = model.calls().getFirst().batch().vacancies().getFirst().id();

            Vacancy refused = vacancies.get(id);
            VacancyAssert.assertThat(refused).hasStatus(VacancyStatus.FETCHED);
            assertThat(refused.lease()).isNull();
        }

        @Test
        void run_refusedVacancy_filterStageDoesNotFailAfterLease() {
            hopelessRun();
            clock.advance(Duration.ofMinutes(31));

            agent().activity();

            assertThat(runs.findLatest(RunStage.FILTER).orElseThrow().errors())
                    .doesNotContain(StageJournal.LEASE_EXPIRED);
        }

        @Test
        void run_nextRunSameCriteria_passesRefusedOver() {
            hopelessRun();

            RunAssert.assertThat(startedAndRun()).hasStopReason(StopReason.DONE).hasCounters(RunCounters.ZERO);
            assertThat(model.calls()).hasSize(3);
        }

        @Test
        void run_refusedVacancy_skippedInStatus() {
            hopelessRun();

            assertThat(service.status().skipped()).isEqualTo(1);
        }

        @Test
        void status_refusedVacancyFilteredByAgent_isSkippedNoMore() {
            hopelessRun();
            Vacancy refused = vacancies.get(
                    model.calls().getFirst().batch().vacancies().getFirst().id());
            Batch batch = agent().nextBatch(EvaluationStage.FILTER, 10, null).orElseThrow();

            agent().submitFilter(batch.id(), List.of(pass(refused)), List.of());

            assertThat(service.status().skipped()).isZero();
        }

        @Test
        void skippedVacancies_refused_listsItWithReasonAndRun() {
            Run run = hopelessRun();
            Vacancy refused = vacancies.get(
                    model.calls().getFirst().batch().vacancies().getFirst().id());

            assertThat(service.skippedVacancies()).singleElement().satisfies(skipped -> {
                assertThat(skipped.vacancyId()).isEqualTo(refused.id());
                assertThat(skipped.title()).isEqualTo(refused.role());
                assertThat(skipped.company()).isEqualTo(refused.company());
                assertThat(skipped.stage()).isEqualTo(RunStage.FILTER);
                assertThat(skipped.reason())
                        .isEqualTo(
                                run.builtIn().orElseThrow().refused().getFirst().reason());
                assertThat(skipped.runId()).isEqualTo(run.id());
                assertThat(skipped.refusedAt()).isEqualTo(run.startedAt());
            });
        }

        @Test
        void skippedVacancies_refusedByTwoRuns_namesLatest() {
            hopelessRun();
            clock.advance(Duration.ofMinutes(5));
            service.resetSkipped();
            clock.advance(Duration.ofMinutes(5));
            Run latest = startedAndRun();

            assertThat(service.skippedVacancies())
                    .singleElement()
                    .satisfies(skipped -> assertThat(skipped.runId()).isEqualTo(latest.id()));
        }

        @Test
        void run_afterReset_takesRefusedAgain() {
            hopelessRun();
            clock.advance(Duration.ofMinutes(5));
            service.resetSkipped();
            model.always(FakeEvaluationModel::passingAll);

            startedAndRun();

            assertThat(model.calls()).hasSize(4);
        }

        @Test
        void status_afterReset_skipsNone() {
            hopelessRun();
            clock.advance(Duration.ofMinutes(5));

            service.resetSkipped();

            assertThat(service.status().skipped()).isZero();
            assertThat(service.skippedVacancies()).isEmpty();
        }

        @Test
        void resetSkipped_keepsRecordOfRun() {
            Run run = hopelessRun();
            clock.advance(Duration.ofMinutes(5));

            service.resetSkipped();

            RunAssert.assertThat(runs.get(run.id())).hasSameStateAs(run);
        }

        @Test
        void resetSkipped_runGoes_isRefused() {
            hopelessRun();
            service.start();

            assertThatThrownBy(service::resetSkipped)
                    .isInstanceOf(IllegalTransitionException.class)
                    .hasMessage("An evaluation by the model is running: reset its skipped vacancies after it ends");
            assertThat(resets.last()).isEmpty();
        }

        private Vacancy secondRefused() {
            clock.advance(Duration.ofMinutes(5));
            Vacancy second = fetched();
            startedAndRun();
            clock.advance(Duration.ofMinutes(5));
            return second;
        }

        private String firstRefusedId() {
            return model.calls().getFirst().batch().vacancies().getFirst().id();
        }

        @Test
        void resetSkipped_oneVacancy_leavesTheOtherSkipped() {
            hopelessRun();
            Vacancy second = secondRefused();

            service.resetSkipped(firstRefusedId());

            assertThat(service.skippedVacancies())
                    .extracting(SkippedVacancy::vacancyId)
                    .containsExactly(second.id());
            assertThat(service.status().skipped()).isEqualTo(1);
        }

        @Test
        void run_afterResetOfOneVacancy_takesThatOneAgain() {
            hopelessRun();
            secondRefused();
            service.resetSkipped(firstRefusedId());
            model.always(FakeEvaluationModel::passingAll);

            startedAndRun();

            assertThat(model.batches().getLast()).containsExactly(firstRefusedId());
        }

        @Test
        void skippedVacancies_refusedAgainAfterResetOfOneVacancy_listsItWithTheNewRun() {
            hopelessRun();
            clock.advance(Duration.ofMinutes(5));
            service.resetSkipped(firstRefusedId());
            clock.advance(Duration.ofMinutes(5));
            Run latest = startedAndRun();

            assertThat(service.skippedVacancies())
                    .singleElement()
                    .satisfies(skipped -> assertThat(skipped.runId()).isEqualTo(latest.id()));
        }

        @Test
        void resetSkipped_vacancyNotSkipped_isRefused() {
            hopelessRun();
            Vacancy waiting = fetched();

            assertThatThrownBy(() -> service.resetSkipped(waiting.id()))
                    .isInstanceOf(IllegalTransitionException.class)
                    .hasMessage("The evaluation by the model does not skip vacancy " + waiting.id());
            assertThat(resets.byVacancy()).isEmpty();
        }

        @Test
        void resetSkipped_unknownVacancy_isRefused() {
            assertThatThrownBy(() -> service.resetSkipped("vacancy-9")).isInstanceOf(UnknownVacancyException.class);
        }

        @Test
        void resetSkipped_oneVacancyWhileRunGoes_isRefused() {
            hopelessRun();
            service.start();

            assertThatThrownBy(() -> service.resetSkipped(firstRefusedId()))
                    .isInstanceOf(IllegalTransitionException.class)
                    .hasMessage("An evaluation by the model is running: reset its skipped vacancies after it ends");
            assertThat(resets.byVacancy()).isEmpty();
        }

        @Test
        void run_nextRunAfterWeek_takesRefusedAgain() {
            hopelessRun();
            clock.advance(Duration.ofDays(8));
            model.always(FakeEvaluationModel::passingAll);

            startedAndRun();

            assertThat(model.calls()).hasSize(4);
        }

        @Test
        void run_nextRunOtherCriteria_takesRefusedAgain() {
            hopelessRun();
            criteria.insert(Journey.CRITERIA.next(
                    CriteriaFixture.create().withNotes("changed").build(), NOW));
            model.always(FakeEvaluationModel::passingAll);

            startedAndRun();

            assertThat(model.calls()).hasSize(4);
        }

        @Test
        void agent_refusedVacancy_getsIt() {
            hopelessRun();
            String id = model.calls().getFirst().batch().vacancies().getFirst().id();

            Batch batch = agent().nextBatch(EvaluationStage.FILTER, 10, null).orElseThrow();

            assertThat(batch.vacancies()).extracting(Vacancy::id).containsExactly(id);
        }

        @Test
        void run_oneVerdictAlwaysInvalid_passesOthersAndRefusesOnlyIt() {
            Vacancy second = fetched();
            model.always(call -> verdictMissingFor(first, call));

            Run run = startedAndRun();

            VacancyAssert.assertThat(vacancies.get(second)).hasStatus(VacancyStatus.NEW);
            VacancyAssert.assertThat(vacancies.get(first)).hasStatus(VacancyStatus.FETCHED);
            assertThat(model.calls().get(1).corrections())
                    .extracting(ModelCorrection::problem)
                    .containsExactly(verdictMissing(first));
            RunAssert.assertThat(run)
                    .hasRefused(new RefusedVacancy(
                            first.id(),
                            RunStage.FILTER,
                            Journey.CRITERIA.version(),
                            verdictMissing(first),
                            first.role(),
                            first.company()))
                    .hasErrors(verdictMissing(first));
        }

        @Test
        void run_goodAnswerThenMalformedCorrections_keepsGoodAndRefusesOnlyTheBad() {
            Vacancy second = fetched();
            model.then(call -> verdictMissingFor(first, call)).always(call -> malformed("no tool call"));

            Run run = startedAndRun();

            assertThat(model.calls()).hasSize(3);
            VacancyAssert.assertThat(vacancies.get(second)).hasStatus(VacancyStatus.NEW);
            assertThat(run.builtIn().orElseThrow().refused())
                    .extracting(RefusedVacancy::vacancyId, RefusedVacancy::reason)
                    .containsExactly(tuple(first.id(), "no tool call"));
        }

        @Test
        void run_alwaysMalformed_refusesWholeBatch() {
            Vacancy second = fetched();
            model.always(call -> malformed("The field verdict is missing"));

            Run run = startedAndRun();

            assertThat(run.builtIn().orElseThrow().refused())
                    .extracting(RefusedVacancy::vacancyId)
                    .containsExactlyInAnyOrder(first.id(), second.id());
            assertThat(model.calls()).hasSize(3);
        }

        @Test
        void run_batchOfOneTooLarge_refusesItAndGoesOn() {
            settings.save(AiSettingsFixture.create().withLimits(1, "2.00").build());
            model.thenFails(ProviderFailure.TOO_LARGE);

            Run run = startedAndRun();

            RunAssert.assertThat(run)
                    .hasStatus(RunStatus.OK)
                    .hasRefused(new RefusedVacancy(
                            first.id(),
                            RunStage.FILTER,
                            Journey.CRITERIA.version(),
                            "The provider refused the request as too large",
                            first.role(),
                            first.company()));
        }
    }

    @Nested
    class Limits {

        @Test
        void run_vacancyLimit_takesNoMoreAndEndsLimit() {
            fetched(2);
            settings.save(AiSettingsFixture.create().withLimits(2, "2.00").build());

            Run run = startedAndRun();

            assertThat(model.batches()).extracting(List::size).containsExactly(2);
            RunAssert.assertThat(run)
                    .isOk()
                    .hasMarks(RunMark.LIMIT)
                    .hasStopReason(StopReason.LIMIT_VACANCIES)
                    .hasCounters(RunCounters.evaluation(4, 4, null));
        }

        @Test
        void run_costLimit_callsNoMoreAndEndsLimit() {
            fetched(10);
            settings.save(AiSettingsFixture.create().withLimits(100, "0.01").build());
            model.always(BuiltInEvaluationServiceFilterTest::costly);

            Run run = startedAndRun();

            assertThat(model.calls()).hasSize(1);
            RunAssert.assertThat(run).hasMarks(RunMark.LIMIT).hasStopReason(StopReason.LIMIT_COST);
        }

        @Test
        void run_costlyHaikuBatch_shrinksTheNextToWhatIsLeft() {
            fetched(11);
            settings.save(AiSettingsFixture.create()
                    .withTier(ModelTier.BALANCED)
                    .withTranslate(false)
                    .withLimits(100, "0.01")
                    .build());
            model.then(call -> new FilterReply.Answered(
                    call.batch().vacancies().stream()
                            .map(FakeEvaluationModel::pass)
                            .toList(),
                    List.of(),
                    NINE_TENTHS_OF_A_CENT_ON_HAIKU,
                    "answer"));

            Run run = startedAndRun();

            assertThat(model.batches()).extracting(List::size).containsExactly(10, 1);
            RunAssert.assertThat(run).hasMarks(RunMark.LIMIT).hasStopReason(StopReason.LIMIT_COST);
            assertThat(run.modelCostUsd()).isLessThan(new BigDecimal("0.01"));
        }

        @Test
        void run_costLimitMidCorrection_releasesBatch() {
            settings.save(AiSettingsFixture.create().withLimits(100, "0.01").build());
            model.then(call -> new FilterReply.Malformed("no tool call", EXPENSIVE, ""));

            Run run = startedAndRun();

            RunAssert.assertThat(run).hasStopReason(StopReason.LIMIT_COST).hasRefused();
            assertThat(vacancies.get(first).lease()).isNull();
        }
    }

    @Nested
    class Ends {

        private void stopLatest() {
            service.stop(runs.findLatest(RunStage.EVALUATE).orElseThrow().id());
        }

        private void pastBatchTime() {
            clock.advance(StageBatches.BATCH_TIME.plusMinutes(1));
        }

        @Test
        void run_stoppedWhileWaitingToRetry_givesCallUpReleasesBatchAndEndsStopped() {
            model.thenWaitsToRetry(this::stopLatest);

            Run run = startedAndRun();

            RunAssert.assertThat(run)
                    .isOk()
                    .hasMarks(RunMark.STOPPED)
                    .hasStopReason(StopReason.STOPPED)
                    .hasCounters(RunCounters.evaluation(1, 0, null));
            assertThat(vacancies.get(first).lease()).isNull();
        }

        @Test
        void run_waitingToRetryNotStopped_goesOn() {
            model.thenWaitsToRetry(() -> {});

            RunAssert.assertThat(startedAndRun()).hasStopReason(StopReason.DONE);
            VacancyAssert.assertThat(vacancies.get(first)).hasStatus(VacancyStatus.NEW);
        }

        @Test
        void run_batchPastItsTimeWhileWaitingToRetry_releasesItAndTakesItAgain() {
            model.thenWaitsToRetry(this::pastBatchTime);

            Run run = startedAndRun();

            assertThat(model.batches()).containsExactly(List.of(first.id()), List.of(first.id()));
            RunAssert.assertThat(run).isOk().hasStopReason(StopReason.DONE).hasRefused();
        }

        @Test
        void run_batchPastItsTimeBeforeCorrection_releasesItWithoutLeaseExpired() {
            model.then(call -> {
                pastBatchTime();
                return malformed("no tool call");
            });

            Run run = startedAndRun();

            assertThat(model.batches()).containsExactly(List.of(first.id()), List.of(first.id()));
            assertThat(model.calls().get(1).corrections()).isEmpty();
            RunAssert.assertThat(run).isOk().hasStopReason(StopReason.DONE).hasRefused();
            assertThat(runs.findLatest(RunStage.FILTER).orElseThrow().errors())
                    .doesNotContain(StageJournal.LEASE_EXPIRED);
        }

        @Test
        void run_stoppedDuringCall_submitsAnswerThenEndsStopped() {
            fetched(10);
            model.then(call -> {
                service.stop(runs.findLatest(RunStage.EVALUATE).orElseThrow().id());
                return FakeEvaluationModel.passingAll(call);
            });

            Run run = startedAndRun();

            assertThat(model.calls()).hasSize(1);
            RunAssert.assertThat(run)
                    .isOk()
                    .hasMarks(RunMark.STOPPED)
                    .hasStopReason(StopReason.STOPPED)
                    .hasCounters(RunCounters.evaluation(10, 10, null));
        }

        @Test
        void run_keyRejected_releasesBatchAndEndsKeyRejected() {
            model.thenFails(ProviderFailure.KEY_REJECTED);

            Run run = startedAndRun();

            RunAssert.assertThat(run)
                    .hasFailedWith("Task hard rules, Anthropic: Anthropic answered with KEY_REJECTED")
                    .hasStopReason(StopReason.KEY_REJECTED);
            assertThat(vacancies.get(first).lease()).isNull();
        }

        @Test
        void run_keyRejected_freesSpellingOfBatch() {
            bernWaits();
            model.thenFails(ProviderFailure.KEY_REJECTED);

            startedAndRun();

            assertThat(model.calls().getFirst().batch().places().spellings()).isNotEmpty();
            assertThat(bernFree()).isTrue();
        }

        @Test
        void run_keyRejected_filterStageDoesNotFailAfterLease() {
            model.thenFails(ProviderFailure.KEY_REJECTED);
            startedAndRun();
            clock.advance(Duration.ofMinutes(31));

            agent().activity();

            assertThat(runs.findLatest(RunStage.FILTER).orElseThrow().errors())
                    .doesNotContain(StageJournal.LEASE_EXPIRED);
        }

        @Test
        void run_criteriaChangeDuringCall_takesBatchAgainWithNewCriteria() {
            model.then(call -> {
                criteria.insert(Journey.CRITERIA.next(CriteriaFixture.create().build(), NOW));
                return FakeEvaluationModel.passingAll(call);
            });

            Run run = startedAndRun();

            assertThat(model.calls())
                    .extracting(call -> call.batch().criteria().version())
                    .containsExactly(1, 2);
            RunAssert.assertThat(run).hasStopReason(StopReason.DONE);
            VacancyAssert.assertThat(vacancies.get(first)).hasStatus(VacancyStatus.NEW);
        }

        @Test
        void run_unknownModelChosenByHand_isMadeToCallTool() {
            settings.save(AiSettingsFixture.create()
                    .withModels("claude-haiku-9", ModelTableFixture.SONNET)
                    .withLimits(100, "0")
                    .build());
            catalog.offers(List.of(
                    HAIKU,
                    SONNET,
                    OfferedModelFixture.of("claude-haiku-9", "Claude Haiku 9", "haiku")
                            .build()));

            RunAssert.assertThat(startedAndRun())
                    .hasUsage(new ModelUsage(anthropic("claude-haiku-9"), TWO_CALLS, null), SONNET_RATING);
            assertThat(model.calls().getFirst().target().forcedToolChoice()).isTrue();
        }
    }
}
