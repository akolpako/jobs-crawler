package io.github.akolpako.jobscrawler.application.evaluation;

import static io.github.akolpako.jobscrawler.application.fake.FakeEvaluationModel.answered;
import static io.github.akolpako.jobscrawler.application.fake.FakeEvaluationModel.malformed;
import static io.github.akolpako.jobscrawler.application.fake.StoredVacancies.store;
import static io.github.akolpako.jobscrawler.domain.fixture.ModelRefFixture.anthropic;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.tuple;

import io.github.akolpako.jobscrawler.application.fake.FakeEvaluationModel;
import io.github.akolpako.jobscrawler.application.fake.ForwardingModelCallJournal;
import io.github.akolpako.jobscrawler.application.port.in.evaluation.EvaluationStage;
import io.github.akolpako.jobscrawler.application.port.out.evaluation.CallCause;
import io.github.akolpako.jobscrawler.application.port.out.evaluation.CallError;
import io.github.akolpako.jobscrawler.application.port.out.evaluation.CallErrorKind;
import io.github.akolpako.jobscrawler.application.port.out.evaluation.CallOutcome;
import io.github.akolpako.jobscrawler.application.port.out.evaluation.FilterCall;
import io.github.akolpako.jobscrawler.application.port.out.evaluation.FilterReply;
import io.github.akolpako.jobscrawler.application.port.out.evaluation.InvalidPart;
import io.github.akolpako.jobscrawler.application.port.out.evaluation.ModelCall;
import io.github.akolpako.jobscrawler.application.port.out.evaluation.ModelCallJournal;
import io.github.akolpako.jobscrawler.application.port.out.evaluation.ModelCorrection;
import io.github.akolpako.jobscrawler.application.port.out.model.ProviderFailure;
import io.github.akolpako.jobscrawler.domain.assertion.RunAssert;
import io.github.akolpako.jobscrawler.domain.fixture.ModelKeyFixture;
import io.github.akolpako.jobscrawler.domain.fixture.ModelTableFixture;
import io.github.akolpako.jobscrawler.domain.model.ProviderKind;
import io.github.akolpako.jobscrawler.domain.model.TokenUsage;
import io.github.akolpako.jobscrawler.domain.run.ModelUsage;
import io.github.akolpako.jobscrawler.domain.run.Run;
import io.github.akolpako.jobscrawler.domain.run.StopReason;
import io.github.akolpako.jobscrawler.domain.vacancy.Vacancy;
import java.math.BigDecimal;
import java.util.List;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

class BuiltInEvaluationServiceCallsTest extends BuiltInHarness {

    private static final TokenUsage TWO_CALLS = FakeEvaluationModel.USAGE.plus(FakeEvaluationModel.USAGE);
    private static final BigDecimal HAIKU_CALL = new BigDecimal("0.0002");
    private static final ModelUsage SONNET_RATING =
            new ModelUsage(anthropic(ModelTableFixture.SONNET), FakeEvaluationModel.USAGE, new BigDecimal("0.004"));
    private static final String WHOLE_PROBLEM = "The field verdict is missing";
    private static final String TEXT_WITHOUT_TOOL_CALL = "a text without the tool call";

    private List<ModelCall> calls(EvaluationStage stage) {
        return modelCalls.calls().stream().filter(call -> call.stage() == stage).toList();
    }

    private ModelCall firstFilterCall() {
        return calls(EvaluationStage.FILTER).getFirst();
    }

    private static @Nullable String problemOf(@Nullable ModelCorrection correction) {
        return correction == null ? null : correction.problem();
    }

    private static String verdictMissing(Vacancy vacancy) {
        return "Vacancy " + vacancy.id() + ": the verdict is missing";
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

    private static final class FailingJournal extends ForwardingModelCallJournal {

        private FailingJournal(ModelCallJournal delegate) {
            super(delegate);
        }

        @Override
        public void record(ModelCall call) {
            throw new IllegalStateException("the journal is down");
        }
    }

    @Nested
    class JournalDown {

        private Run runWithFailingJournal() {
            String runId = serviceWith(new FailingJournal(modelCalls)).start();
            executor.runAll();
            return runs.get(runId);
        }

        @Test
        void run_journalThrows_endsAsWithoutIt() {
            Run run = runWithFailingJournal();

            RunAssert.assertThat(run)
                    .isOk()
                    .hasStopReason(StopReason.DONE)
                    .hasErrors()
                    .hasUsage(
                            new ModelUsage(anthropic(ModelTableFixture.HAIKU), TWO_CALLS, HAIKU_CALL.add(HAIKU_CALL)),
                            SONNET_RATING);
            assertThat(modelCalls.calls()).isEmpty();
        }
    }

    @Nested
    class Recorded {

        @Test
        void run_everythingTaken_recordsCallWithoutAnswer() {
            Run run = startedAndRun();

            assertThat(firstFilterCall())
                    .returns(run.id(), ModelCall::runId)
                    .returns(1, ModelCall::attempt)
                    .returns(CallCause.FIRST, ModelCall::cause)
                    .returns(ProviderKind.ANTHROPIC, ModelCall::provider)
                    .returns(ModelTableFixture.HAIKU, ModelCall::model)
                    .returns(FakeEvaluationModel.USAGE, ModelCall::usage)
                    .returns(HAIKU_CALL, ModelCall::costUsd)
                    .returns(null, ModelCall::correction)
                    .returns(null, ModelCall::answer)
                    .extracting(ModelCall::outcome)
                    .returns(List.of(first.id()), CallOutcome::asked)
                    .returns(1, CallOutcome::returned)
                    .returns(List.of(first.id()), CallOutcome::accepted)
                    .returns(false, CallOutcome::refusedAny);
        }

        @Test
        void run_bothStages_recordsCallOfEach() {
            startedAndRun();

            assertThat(modelCalls.calls())
                    .extracting(ModelCall::stage, ModelCall::model)
                    .containsExactly(
                            tuple(EvaluationStage.FILTER, ModelTableFixture.HAIKU),
                            tuple(EvaluationStage.RATING, ModelTableFixture.SONNET));
        }

        @Test
        void run_anyCall_holdsNoKey() {
            startedAndRun();

            assertThat(modelCalls.calls())
                    .isNotEmpty()
                    .allSatisfy(call -> assertThat(call.toString()).doesNotContain(ModelKeyFixture.KEY));
        }

        @Test
        void run_partNotInShape_keepsAnswerAndRecordsCorrection() {
            Vacancy second = store(vacancies, journeys.discovered(NOW).fetched());
            model.then(call -> verdictMissingFor(first, call));

            startedAndRun();

            List<ModelCall> filter = calls(EvaluationStage.FILTER);
            assertThat(filter.getFirst())
                    .returns("answer 1", ModelCall::answer)
                    .extracting(ModelCall::outcome)
                    .returns(List.of(second.id()), CallOutcome::accepted)
                    .returns(
                            List.of(new CallError(first.id(), CallErrorKind.PART_SHAPE, verdictMissing(first))),
                            CallOutcome::errors);
            assertThat(filter.get(1))
                    .returns(2, ModelCall::attempt)
                    .returns(CallCause.CORRECTION, ModelCall::cause)
                    .returns(null, ModelCall::answer)
                    .returns(verdictMissing(first), call -> problemOf(call.correction()))
                    .extracting(ModelCall::outcome)
                    .returns(List.of(first.id()), CallOutcome::asked);
        }

        @Test
        void run_wholeAnswerMalformed_refusesEveryVacancyOfIt() {
            model.then(call -> malformed(WHOLE_PROBLEM));

            startedAndRun();

            assertThat(firstFilterCall())
                    .returns(TEXT_WITHOUT_TOOL_CALL, ModelCall::answer)
                    .extracting(ModelCall::outcome)
                    .returns(0, CallOutcome::returned)
                    .returns(
                            List.of(new CallError(first.id(), CallErrorKind.WHOLE_ANSWER, WHOLE_PROBLEM)),
                            CallOutcome::errors);
        }

        @Test
        void run_providerFails_recordsFailureWithoutAnswer() {
            model.thenFails(ProviderFailure.KEY_REJECTED);

            startedAndRun();

            assertThat(firstFilterCall())
                    .returns(ProviderFailure.KEY_REJECTED, ModelCall::failure)
                    .returns(null, ModelCall::answer)
                    .returns(CallOutcome.unanswered(List.of(first.id())), ModelCall::outcome);
        }
    }
}
