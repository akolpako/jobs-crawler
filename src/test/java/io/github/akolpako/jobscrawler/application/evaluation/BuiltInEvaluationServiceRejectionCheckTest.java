package io.github.akolpako.jobscrawler.application.evaluation;

import static io.github.akolpako.jobscrawler.application.fake.FakeEvaluationModel.answered;
import static io.github.akolpako.jobscrawler.application.fake.FakeEvaluationModel.checked;
import static io.github.akolpako.jobscrawler.application.fake.FakeEvaluationModel.confirmed;
import static io.github.akolpako.jobscrawler.application.fake.FakeEvaluationModel.denied;
import static io.github.akolpako.jobscrawler.application.fake.FakeEvaluationModel.malformed;
import static io.github.akolpako.jobscrawler.application.fake.FakeEvaluationModel.malformedCheck;
import static io.github.akolpako.jobscrawler.application.fake.FakeEvaluationModel.pass;
import static io.github.akolpako.jobscrawler.application.fake.FakeEvaluationModel.reject;
import static io.github.akolpako.jobscrawler.application.fake.StoredVacancies.store;
import static io.github.akolpako.jobscrawler.domain.fixture.ModelRefFixture.anthropic;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.tuple;

import io.github.akolpako.jobscrawler.application.fake.FakeEvaluationModel;
import io.github.akolpako.jobscrawler.application.port.in.evaluation.EvaluationStage;
import io.github.akolpako.jobscrawler.application.port.in.evaluation.FilterSubmission;
import io.github.akolpako.jobscrawler.application.port.in.evaluation.GuidePart;
import io.github.akolpako.jobscrawler.application.port.in.place.PlaceAnswer;
import io.github.akolpako.jobscrawler.application.port.in.place.SpellingAnswer;
import io.github.akolpako.jobscrawler.application.port.out.evaluation.CallCause;
import io.github.akolpako.jobscrawler.application.port.out.evaluation.CallOutcome;
import io.github.akolpako.jobscrawler.application.port.out.evaluation.ClaimAnswer;
import io.github.akolpako.jobscrawler.application.port.out.evaluation.FilterReply;
import io.github.akolpako.jobscrawler.application.port.out.evaluation.InvalidPart;
import io.github.akolpako.jobscrawler.application.port.out.evaluation.ModelCall;
import io.github.akolpako.jobscrawler.application.port.out.evaluation.ModelCorrection;
import io.github.akolpako.jobscrawler.application.port.out.evaluation.RejectionCheckCall;
import io.github.akolpako.jobscrawler.application.port.out.evaluation.RejectionCheckReply;
import io.github.akolpako.jobscrawler.application.port.out.evaluation.RejectionClaim;
import io.github.akolpako.jobscrawler.application.port.out.model.ProviderFailure;
import io.github.akolpako.jobscrawler.domain.assertion.RunAssert;
import io.github.akolpako.jobscrawler.domain.assertion.VacancyAssert;
import io.github.akolpako.jobscrawler.domain.evaluation.Criteria;
import io.github.akolpako.jobscrawler.domain.evaluation.FilterResult.Verdict;
import io.github.akolpako.jobscrawler.domain.evaluation.FilterVerdict;
import io.github.akolpako.jobscrawler.domain.evaluation.RuleBreach;
import io.github.akolpako.jobscrawler.domain.fixture.AiSettingsFixture;
import io.github.akolpako.jobscrawler.domain.fixture.CriteriaFixture;
import io.github.akolpako.jobscrawler.domain.fixture.Journey;
import io.github.akolpako.jobscrawler.domain.fixture.ModelTableFixture;
import io.github.akolpako.jobscrawler.domain.fixture.PlaceAliasFixture;
import io.github.akolpako.jobscrawler.domain.fixture.PlaceFixture;
import io.github.akolpako.jobscrawler.domain.fixture.VacancyFixture;
import io.github.akolpako.jobscrawler.domain.model.TokenUsage;
import io.github.akolpako.jobscrawler.domain.place.PlaceStep;
import io.github.akolpako.jobscrawler.domain.run.ModelUsage;
import io.github.akolpako.jobscrawler.domain.run.Run;
import io.github.akolpako.jobscrawler.domain.run.RunMark;
import io.github.akolpako.jobscrawler.domain.run.RunStage;
import io.github.akolpako.jobscrawler.domain.run.StopReason;
import io.github.akolpako.jobscrawler.domain.vacancy.Vacancy;
import io.github.akolpako.jobscrawler.domain.vacancy.VacancyStatus;
import java.math.BigDecimal;
import java.util.Arrays;
import java.util.List;
import java.util.function.Function;
import java.util.stream.Stream;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;

class BuiltInEvaluationServiceRejectionCheckTest extends BuiltInHarness {

    private static final String QUOTE = "We build payment systems";
    private static final String OTHER_QUOTE = "German is a plus";
    private static final String QUOTE_NOT_IN_THE_TEXT = "Two years of experience";
    private static final Criteria.Mark OFFICE_MARK = new Criteria.Mark("office", null);
    private static final TokenUsage EXPENSIVE = new TokenUsage(100_000, 0, 0, 0, 0);
    private static final TokenUsage TWO_CALLS = FakeEvaluationModel.USAGE.plus(FakeEvaluationModel.USAGE);
    private static final BigDecimal TWO_HAIKU_CALLS = new BigDecimal("0.0004");
    private static final String TEXT_WITHOUT_TOOL_CALL = "a text without the tool call";
    private static final String BREAKS_MISSING = "The field breaks is missing";

    private static FilterSubmission rejection(Vacancy vacancy, List<Criteria.Mark> marks, RuleBreach... rules) {
        return new FilterSubmission(
                vacancy.id(), vacancy.role(), new FilterVerdict(Verdict.REJECT, List.of(rules), marks));
    }

    private static FilterReply verdicts(FilterSubmission... verdicts) {
        return answered(List.of(verdicts), List.of());
    }

    private void filterRejects(String... rules) {
        RuleBreach[] breaches =
                Arrays.stream(rules).map(rule -> new RuleBreach(rule, QUOTE)).toArray(RuleBreach[]::new);
        model.then(call -> verdicts(rejection(first, List.of(OFFICE_MARK), breaches)));
    }

    private static Function<RejectionCheckCall, RejectionCheckReply> answering(
            Function<RejectionClaim, ClaimAnswer> answer) {
        return call -> checked(call.claims().stream().map(answer).toList());
    }

    private static ClaimAnswer deniedLevelOnly(RejectionClaim claim) {
        return claim.rule().key().equals("level") ? denied(claim) : confirmed(claim);
    }

    private static List<String> rulesOf(RejectionCheckCall call) {
        return call.claims().stream().map(claim -> claim.rule().key()).toList();
    }

    private Vacancy firstStored() {
        return vacancies.get(first);
    }

    private Vacancy second() {
        return store(vacancies, VacancyFixture.create().withId("vacancy-second").fetched());
    }

    private void useCriteria(CriteriaFixture changed) {
        criteria.insert(Journey.CRITERIA.next(changed.build(), NOW));
    }

    @Nested
    class Verdicts {

        @Test
        void run_ruleConfirmed_filtersVacancy() {
            filterRejects("level");
            model.thenChecks(answering(FakeEvaluationModel::confirmed));

            startedAndRun();

            VacancyAssert.assertThat(firstStored()).hasStatus(VacancyStatus.FILTERED);
        }

        @Test
        void run_oneCaseOfFailNamed_filtersVacancy() {
            filterRejects("level");
            model.thenChecks(
                    answering(claim -> new ClaimAnswer(claim.id(), "a junior role", "junior", ClaimAnswer.Breaks.YES)));

            startedAndRun();

            VacancyAssert.assertThat(firstStored()).hasStatus(VacancyStatus.FILTERED);
        }

        static Stream<Arguments> notConfirming() {
            return Stream.of(
                    Arguments.of("Junior", ClaimAnswer.Breaks.NO),
                    Arguments.of("Junior", ClaimAnswer.Breaks.UNSURE),
                    Arguments.of("Five years of experience", ClaimAnswer.Breaks.YES),
                    Arguments.of("Pure management", ClaimAnswer.Breaks.YES),
                    Arguments.of("", ClaimAnswer.Breaks.YES));
        }

        @ParameterizedTest
        @MethodSource("notConfirming")
        void run_ruleNotConfirmed_passesToRatingWithMarks(String failCase, ClaimAnswer.Breaks breaks) {
            filterRejects("level");
            model.thenChecks(answering(claim -> new ClaimAnswer(claim.id(), "five years", failCase, breaks)));

            startedAndRun();

            VacancyAssert.assertThat(firstStored())
                    .hasStatus(VacancyStatus.NEW)
                    .evaluation()
                    .hasMarks(OFFICE_MARK);
        }

        @Test
        void run_oneOfTwoRulesConfirmed_filtersByIt() {
            filterRejects("level", "role");
            model.thenChecks(answering(BuiltInEvaluationServiceRejectionCheckTest::deniedLevelOnly));

            startedAndRun();

            VacancyAssert.assertThat(firstStored()).hasStatus(VacancyStatus.FILTERED);
            assertThat(firstStored().evaluation().findFilter().orElseThrow().rules())
                    .extracting(RuleBreach::criterion)
                    .containsExactly("role");
        }

        @Test
        void run_claimAnsweredTwiceDifferently_passes() {
            filterRejects("level");
            model.thenChecks(call -> checked(List.of(
                    confirmed(call.claims().getFirst()), denied(call.claims().getFirst()))));

            startedAndRun();

            VacancyAssert.assertThat(firstStored()).hasStatus(VacancyStatus.NEW);
        }

        @Test
        void run_oneOfTwoVacanciesConfirmed_passesOnlyTheOther() {
            Vacancy second = second();
            model.then(call -> verdicts(reject(first, "level", QUOTE), reject(second, "role", QUOTE)));
            model.thenChecks(answering(BuiltInEvaluationServiceRejectionCheckTest::deniedLevelOnly));

            startedAndRun();

            VacancyAssert.assertThat(firstStored()).hasStatus(VacancyStatus.NEW);
            VacancyAssert.assertThat(vacancies.get(second)).hasStatus(VacancyStatus.FILTERED);
        }

        @Test
        void run_lackOfWhatRuleAsksConfirmed_filtersVacancy() {
            useCriteria(CriteriaFixture.create()
                    .withHardRules(new Criteria.HardRule(
                            "stack", "Stack", "the main language is not Kotlin", null, "Kotlin on the server")));
            model.then(call -> verdicts(reject(first, "stack", QUOTE)));
            model.thenChecks(answering(claim -> new ClaimAnswer(
                    claim.id(),
                    "payment systems in Java and Spring",
                    "the main language is not Kotlin",
                    ClaimAnswer.Breaks.YES)));

            startedAndRun();

            VacancyAssert.assertThat(firstStored()).hasStatus(VacancyStatus.FILTERED);
        }
    }

    @Nested
    class CountryRule {

        private static final SpellingAnswer BALZERS_IN_LIECHTENSTEIN = new SpellingAnswer(
                "balzers",
                new PlaceAnswer.Located(List.of(List.of(
                        PlaceStep.country("LI"), PlaceStep.region("LI-01", "Balzers"), PlaceStep.city("Balzers")))));

        private Vacancy abroad;

        @BeforeEach
        void vacancyAbroad() {
            useCriteria(CriteriaFixture.create().withCountryRule("CH"));
            places.insert(PlaceFixture.country().unsaved().build());
            places.insertAlias(
                    PlaceAliasFixture.create().unsaved().withRaw("Balzers").build());
            abroad = store(
                    vacancies,
                    VacancyFixture.create()
                            .withId("vacancy-balzers")
                            .withCity("Balzers")
                            .fetched());
            model.then(call -> answered(
                    List.of(pass(first), reject(abroad, "country", "Balzers")), List.of(BALZERS_IN_LIECHTENSTEIN)));
        }

        @Test
        void run_confirmed_filtersVacancy() {
            startedAndRun();

            assertThat(model.checkCalls())
                    .singleElement()
                    .extracting(BuiltInEvaluationServiceRejectionCheckTest::rulesOf)
                    .isEqualTo(List.of("country"));
            VacancyAssert.assertThat(vacancies.get(abroad)).hasStatus(VacancyStatus.FILTERED);
        }

        @Test
        void run_denied_passes() {
            model.thenChecks(answering(FakeEvaluationModel::denied));

            startedAndRun();

            VacancyAssert.assertThat(vacancies.get(abroad)).hasStatus(VacancyStatus.NEW);
        }
    }

    @Nested
    class Calls {

        @Test
        void run_noRejection_makesNoCheck() {
            startedAndRun();

            assertThat(model.checkCalls()).isEmpty();
        }

        @Test
        void run_rejectionsInOneAnswer_areCheckedInOneCall() {
            Vacancy second = second();
            model.then(call -> verdicts(
                    rejection(first, List.of(), new RuleBreach("level", QUOTE), new RuleBreach("role", OTHER_QUOTE)),
                    reject(second, "language", OTHER_QUOTE)));

            startedAndRun();

            assertThat(model.checkCalls()).singleElement().satisfies(call -> {
                assertThat(call.guide()).isEqualTo(new EvaluationGuides().part(GuidePart.FILTER_CHECK));
                assertThat(call.target().model()).isEqualTo(ModelTableFixture.HAIKU);
                assertThat(call.corrections()).isEmpty();
                assertThat(call.claims())
                        .extracting(
                                RejectionClaim::id,
                                RejectionClaim::vacancyId,
                                claim -> claim.rule().key(),
                                RejectionClaim::quote)
                        .containsExactly(
                                tuple("1", first.id(), "level", QUOTE),
                                tuple("2", first.id(), "role", OTHER_QUOTE),
                                tuple("3", second.id(), "language", OTHER_QUOTE));
            });
        }

        @Test
        void run_ruleTheServerRefuses_isNotChecked() {
            model.then(call -> verdicts(rejection(
                    first,
                    List.of(),
                    new RuleBreach("level", QUOTE_NOT_IN_THE_TEXT),
                    new RuleBreach("office", QUOTE))));

            startedAndRun();

            assertThat(model.checkCalls()).isEmpty();
        }

        @Test
        void run_rejectionInCorrectedAnswer_isChecked() {
            model.then(call -> malformed("no tool call"));
            filterRejects("level");
            model.thenChecks(answering(FakeEvaluationModel::denied));

            startedAndRun();

            assertThat(model.checkCalls()).hasSize(1);
            VacancyAssert.assertThat(firstStored()).hasStatus(VacancyStatus.NEW);
        }

        @Test
        void run_rejectionsInTwoAnswersOfABatch_areCheckedEach() {
            Vacancy second = second();
            model.then(call -> verdicts(reject(first, "level", QUOTE)))
                    .then(call -> verdicts(reject(second, "level", QUOTE)));

            startedAndRun();

            assertThat(model.checkCalls())
                    .extracting(call -> call.claims().getFirst().vacancyId())
                    .containsExactly(first.id(), second.id());
            VacancyAssert.assertThat(firstStored()).hasStatus(VacancyStatus.FILTERED);
            VacancyAssert.assertThat(vacancies.get(second)).hasStatus(VacancyStatus.FILTERED);
        }
    }

    @Nested
    class UnusableCheck {

        @Test
        void run_malformedOnce_isAskedAgainAndConfirms() {
            filterRejects("level");
            model.thenChecks(call -> malformedCheck("no tool call"));

            startedAndRun();

            assertThat(model.checkCalls())
                    .extracting(RejectionCheckCall::corrections)
                    .containsExactly(
                            List.of(), List.of(new ModelCorrection(TEXT_WITHOUT_TOOL_CALL, "no tool call", null)));
            VacancyAssert.assertThat(firstStored()).hasStatus(VacancyStatus.FILTERED);
        }

        @Test
        void run_malformedTwice_passesWithoutAThirdCall() {
            filterRejects("level");
            model.thenChecks(call -> malformedCheck("no tool call")).thenChecks(call -> malformedCheck("no tool call"));

            Run run = startedAndRun();

            assertThat(model.checkCalls()).hasSize(2);
            VacancyAssert.assertThat(firstStored()).hasStatus(VacancyStatus.NEW);
            RunAssert.assertThat(run).isOk().hasRefused();
        }

        @Test
        void run_claimsMissingAndNotInShape_areAskedAgainAlone() {
            filterRejects("level", "role", "language");
            model.thenChecks(call -> checked(
                    List.of(confirmed(call.claims().getFirst())), List.of(new InvalidPart("2", BREAKS_MISSING))));

            startedAndRun();

            assertThat(model.checkCalls().getLast().corrections())
                    .containsExactly(new ModelCorrection(
                            "check 1",
                            BREAKS_MISSING + "\nGive one answer for every claim of the list; missing: [3]",
                            "the claims [2, 3]"));
        }

        @Test
        void run_claimMissingTwice_dropsOnlyItsRule() {
            filterRejects("level", "role");
            model.thenChecks(call -> checked(List.of(confirmed(call.claims().getFirst()))))
                    .thenChecks(call -> checked(List.of()));

            startedAndRun();

            assertThat(firstStored().evaluation().findFilter().orElseThrow().rules())
                    .extracting(RuleBreach::criterion)
                    .containsExactly("level");
        }

        @Test
        void run_answerOnUnknownClaim_isAskedAgain() {
            filterRejects("level");
            model.thenChecks(call -> checked(List.of(new ClaimAnswer("9", "", "", ClaimAnswer.Breaks.NO))));

            startedAndRun();

            assertThat(model.checkCalls().getLast().corrections())
                    .extracting(ModelCorrection::problem)
                    .containsExactly("Give one answer for every claim of the list; missing: [1]\n"
                            + "Not claims of this list: [9]");
        }
    }

    @Nested
    class Ends {

        private Vacancy second;

        private RejectionCheckReply malformedAfter(Runnable meanwhile) {
            meanwhile.run();
            return malformedCheck("no tool call");
        }

        private FilterReply passAndRejectionAfter(Runnable meanwhile) {
            meanwhile.run();
            return verdicts(reject(first, "level", QUOTE), pass(second));
        }

        private void stopLatest() {
            service.stop(runs.findLatest(RunStage.EVALUATE).orElseThrow().id());
        }

        private void pastBatchTime() {
            clock.advance(StageBatches.BATCH_TIME.plusMinutes(1));
        }

        @BeforeEach
        void secondVacancy() {
            second = second();
        }

        @Test
        void run_stoppedBeforeCheck_keepsPassesAndPutsRejectionBack() {
            model.then(call -> passAndRejectionAfter(this::stopLatest));

            Run run = startedAndRun();

            assertThat(model.checkCalls()).isEmpty();
            RunAssert.assertThat(run).hasStopReason(StopReason.STOPPED).hasRefused();
            VacancyAssert.assertThat(firstStored()).hasStatus(VacancyStatus.FETCHED);
            assertThat(firstStored().lease()).isNull();
            VacancyAssert.assertThat(vacancies.get(second)).hasStatus(VacancyStatus.PASSED);
        }

        @Test
        void run_stoppedDuringUnusableCheck_isNotAskedAgain() {
            filterRejects("level");
            model.thenChecks(call -> malformedAfter(this::stopLatest));

            Run run = startedAndRun();

            assertThat(model.checkCalls()).hasSize(1);
            RunAssert.assertThat(run).hasStopReason(StopReason.STOPPED);
            VacancyAssert.assertThat(firstStored()).hasStatus(VacancyStatus.FETCHED);
            assertThat(firstStored().lease()).isNull();
        }

        @Test
        void run_batchTimeOverBeforeCheck_takesRejectionAgain() {
            model.then(call -> passAndRejectionAfter(this::pastBatchTime));

            Run run = startedAndRun();

            assertThat(model.batches()).containsExactly(List.of(first.id(), second.id()), List.of(first.id()));
            assertThat(model.checkCalls()).isEmpty();
            RunAssert.assertThat(run).isOk().hasStopReason(StopReason.DONE).hasRefused();
        }

        @Test
        void run_costLimitReachedByFilter_makesNoCheck() {
            settings.save(AiSettingsFixture.create().withLimits(100, "0.01").build());
            model.then(call -> new FilterReply.Answered(
                    List.of(reject(first, "level", QUOTE), pass(second)), List.of(), EXPENSIVE, "answer"));

            Run run = startedAndRun();

            assertThat(model.checkCalls()).isEmpty();
            RunAssert.assertThat(run).hasMarks(RunMark.LIMIT).hasStopReason(StopReason.LIMIT_COST);
            VacancyAssert.assertThat(firstStored()).hasStatus(VacancyStatus.FETCHED);
            assertThat(firstStored().lease()).isNull();
        }

        @Test
        void run_keyRejectedAtCheck_failsAndPutsRejectionBack() {
            model.then(call -> verdicts(reject(first, "level", QUOTE), pass(second)));
            model.thenCheckFails(ProviderFailure.KEY_REJECTED);

            Run run = startedAndRun();

            RunAssert.assertThat(run)
                    .hasFailedWith("Task rejection check, Anthropic: Anthropic answered with KEY_REJECTED");
            VacancyAssert.assertThat(firstStored()).hasStatus(VacancyStatus.FETCHED);
            assertThat(firstStored().lease()).isNull();
        }
    }

    @Nested
    class Journaled {

        private List<ModelCall> filterCalls() {
            return modelCalls.calls().stream()
                    .filter(call -> call.stage() == EvaluationStage.FILTER)
                    .toList();
        }

        @Test
        void run_check_isCountedInUsageAndCost() {
            filterRejects("level");

            Run run = startedAndRun();

            RunAssert.assertThat(run)
                    .hasUsage(new ModelUsage(anthropic(ModelTableFixture.HAIKU), TWO_CALLS, TWO_HAIKU_CALLS));
        }

        @Test
        void run_correctedFilterAndCorrectedCheck_numbersCallsOfTheBatch() {
            model.then(call -> malformed("no tool call"));
            filterRejects("level");
            model.thenChecks(call -> malformedCheck("no tool call"));

            startedAndRun();

            assertThat(filterCalls())
                    .extracting(ModelCall::attempt, ModelCall::cause)
                    .containsExactlyInAnyOrder(
                            tuple(1, CallCause.FIRST),
                            tuple(2, CallCause.CORRECTION),
                            tuple(3, CallCause.REJECTION_CHECK),
                            tuple(4, CallCause.REJECTION_CHECK));
        }

        @Test
        void run_check_recordsItsVacancyAsAskedAndAccepted() {
            filterRejects("level");

            startedAndRun();

            assertThat(filterCalls())
                    .filteredOn(ModelCall::cause, CallCause.REJECTION_CHECK)
                    .singleElement()
                    .returns(FakeEvaluationModel.USAGE, ModelCall::usage)
                    .extracting(ModelCall::outcome)
                    .returns(List.of(first.id()), CallOutcome::asked)
                    .returns(1, CallOutcome::returned)
                    .returns(List.of(first.id()), CallOutcome::accepted)
                    .returns(false, CallOutcome::refusedAny);
        }

        @Test
        void run_providerFailsAtCheck_doesNotCallRejectionMissingInFilterAnswer() {
            filterRejects("level");
            model.thenCheckFails(ProviderFailure.KEY_REJECTED);

            startedAndRun();

            assertThat(filterCalls())
                    .filteredOn(ModelCall::cause, CallCause.FIRST)
                    .singleElement()
                    .extracting(ModelCall::outcome)
                    .returns(1, CallOutcome::returned)
                    .returns(false, CallOutcome::refusedAny);
        }
    }
}
