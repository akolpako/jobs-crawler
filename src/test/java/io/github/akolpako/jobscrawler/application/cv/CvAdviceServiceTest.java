package io.github.akolpako.jobscrawler.application.cv;

import static io.github.akolpako.jobscrawler.application.fake.StoredVacancies.store;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import io.github.akolpako.jobscrawler.application.fake.FakeCvAdviceModel;
import io.github.akolpako.jobscrawler.application.fake.ForwardingCvFitRepository;
import io.github.akolpako.jobscrawler.application.fake.ForwardingCvRepository;
import io.github.akolpako.jobscrawler.application.fake.ForwardingRunRepository;
import io.github.akolpako.jobscrawler.application.fake.MutableClock;
import io.github.akolpako.jobscrawler.application.port.in.cv.AdviceAvailability;
import io.github.akolpako.jobscrawler.application.port.in.cv.AdviceProgress;
import io.github.akolpako.jobscrawler.application.port.in.cv.CvAdviceRunningException;
import io.github.akolpako.jobscrawler.application.port.in.cv.CvFitView;
import io.github.akolpako.jobscrawler.application.port.in.cv.CvMissingException;
import io.github.akolpako.jobscrawler.application.port.in.cv.CvReviewView;
import io.github.akolpako.jobscrawler.application.port.out.cv.CvAdviceLock;
import io.github.akolpako.jobscrawler.application.port.out.cv.CvFitRepository;
import io.github.akolpako.jobscrawler.application.port.out.cv.CvRepository;
import io.github.akolpako.jobscrawler.application.port.out.cv.CvReviewCall;
import io.github.akolpako.jobscrawler.application.port.out.cv.CvReviewReply;
import io.github.akolpako.jobscrawler.application.port.out.evaluation.ModelCorrection;
import io.github.akolpako.jobscrawler.application.port.out.model.ProviderFailure;
import io.github.akolpako.jobscrawler.application.port.out.run.RunRepository;
import io.github.akolpako.jobscrawler.domain.assertion.RunAssert;
import io.github.akolpako.jobscrawler.domain.cv.Cv;
import io.github.akolpako.jobscrawler.domain.cv.advice.CvFitAdvice;
import io.github.akolpako.jobscrawler.domain.cv.advice.CvReview;
import io.github.akolpako.jobscrawler.domain.cv.advice.FitKeyword;
import io.github.akolpako.jobscrawler.domain.cv.advice.FitRecommendation;
import io.github.akolpako.jobscrawler.domain.fixture.AiSettingsFixture;
import io.github.akolpako.jobscrawler.domain.fixture.CvExtractFixture;
import io.github.akolpako.jobscrawler.domain.fixture.CvFitAdviceFixture;
import io.github.akolpako.jobscrawler.domain.fixture.CvFixture;
import io.github.akolpako.jobscrawler.domain.fixture.CvRecommendationFixture;
import io.github.akolpako.jobscrawler.domain.fixture.CvReviewFixture;
import io.github.akolpako.jobscrawler.domain.fixture.FitKeywordFixture;
import io.github.akolpako.jobscrawler.domain.fixture.FitRecommendationFixture;
import io.github.akolpako.jobscrawler.domain.fixture.ModelKeyFixture;
import io.github.akolpako.jobscrawler.domain.fixture.ModelTableFixture;
import io.github.akolpako.jobscrawler.domain.fixture.OfferedModelFixture;
import io.github.akolpako.jobscrawler.domain.fixture.RunFixture;
import io.github.akolpako.jobscrawler.domain.fixture.VacancyFixture;
import io.github.akolpako.jobscrawler.domain.model.AiSettings;
import io.github.akolpako.jobscrawler.domain.model.AiTask;
import io.github.akolpako.jobscrawler.domain.model.ModelTier;
import io.github.akolpako.jobscrawler.domain.model.ProviderKind;
import io.github.akolpako.jobscrawler.domain.model.StageWorker;
import io.github.akolpako.jobscrawler.domain.run.CvAdviceRun;
import io.github.akolpako.jobscrawler.domain.run.Run;
import io.github.akolpako.jobscrawler.domain.run.RunStage;
import io.github.akolpako.jobscrawler.domain.run.RunStatus;
import io.github.akolpako.jobscrawler.domain.run.RunTrigger;
import io.github.akolpako.jobscrawler.domain.run.StopReason;
import io.github.akolpako.jobscrawler.domain.shared.IllegalTransitionException;
import io.github.akolpako.jobscrawler.domain.shared.InvalidValueException;
import io.github.akolpako.jobscrawler.domain.shared.MainLanguage;
import io.github.akolpako.jobscrawler.domain.vacancy.Vacancy;
import io.github.akolpako.jobscrawler.domain.vacancy.VacancyStatus;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.function.Function;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.EnumSource;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;

class CvAdviceServiceTest extends CvAdviceHarness {

    private static final String INVENTED_PHONE = "+41 79 " + "000 00 00";
    private static final String CONTACTS_CV = "Alex Example\nalex@example.com, " + INVENTED_PHONE + "\n"
            + "https://www.linkedin.com/in/alex-example\nSenior Java Engineer at Example Systems AG\n";
    private static final String KOTLIN_TEXT = "We build payment systems. Experience with Kotlin is a must.";
    private static final String NOT_IN_CV = "Lead Architect at Made Up Corp";
    private static final String INVENTED_METRIC = "Say you cut the build time by 40%";

    private final CvAdviceService service = serviceOver(runs);

    private CvAdviceService serviceOver(RunRepository journalRuns) {
        return serviceOver(journalRuns, fits);
    }

    private CvAdviceService serviceOver(RunRepository journalRuns, CvFitRepository storedFits) {
        return serviceOver(journalRuns, storedFits, records);
    }

    private Run reviewedAndRun() {
        String runId = service.startReview();
        executor.runAll();
        return runs.get(runId);
    }

    private CvReview storedReview() {
        return records.find().orElseThrow().review();
    }

    private Vacancy shortlisted() {
        return store(vacancies, VacancyFixture.create().withText(KOTLIN_TEXT).decided(VacancyStatus.SHORTLISTED));
    }

    private void storeCv(String text) {
        records.save(CvFixture.create()
                .withCvId("cv-2")
                .withExtract(CvExtractFixture.create().withText(text).build())
                .withVersion(0L)
                .build());
    }

    @Nested
    class Review {

        @Test
        void startReview_run_storesRecommendationsOfTheLargeModel() {
            Run run = reviewedAndRun();

            RunAssert.assertThat(run)
                    .isOk()
                    .hasStage(RunStage.CV)
                    .hasSource("general")
                    .hasCvAdviceEnded(StopReason.DONE)
                    .hasCvAdviceModel(ModelTableFixture.SONNET);
            assertThat(storedReview().recommendations())
                    .containsExactly(CvRecommendationFixture.create().build());
        }

        @Test
        void startReview_noCv_throwsMissing() {
            records.delete(0L);

            assertThatThrownBy(service::startReview).isInstanceOf(CvMissingException.class);
        }

        @Test
        void startReview_noKey_refusesWithKeyMissing() {
            keys.delete(ProviderKind.ANTHROPIC);

            assertThatThrownBy(service::startReview)
                    .isInstanceOf(InvalidValueException.class)
                    .hasMessageContaining("has no key");
        }

        @Test
        void startReview_adviceOff_refuses() {
            settings.save(AiSettingsFixture.create().withCvAdvice(false).build());

            assertThatThrownBy(service::startReview)
                    .isInstanceOf(InvalidValueException.class)
                    .hasMessageContaining("CV advice is off");
        }

        @Test
        void startReview_cvWithoutText_refuses() {
            storeCv("");

            assertThatThrownBy(service::startReview)
                    .isInstanceOf(InvalidValueException.class)
                    .hasMessageContaining("no text");
        }

        @Test
        void startReview_secondWhileFirstGoes_throwsRunningWithFirst() {
            String first = service.startReview();

            assertThatThrownBy(service::startReview)
                    .isInstanceOfSatisfying(
                            CvAdviceRunningException.class,
                            e -> assertThat(e.runIds()).containsExactly(first));
        }

        @Test
        void startReview_cvReplacedDuringCall_endsOutdatedAndStoresNothing() {
            model.thenReviews(replacingCvMeanwhile());

            Run run = reviewedAndRun();

            RunAssert.assertThat(run).isOk().hasCvAdviceEnded(StopReason.OUTDATED);
            assertThat(storedReview()).isNull();
        }

        private Function<CvReviewCall, CvReviewReply> replacingCvMeanwhile() {
            return call -> {
                storeCv("Alex Example\nanother CV");
                return FakeCvAdviceModel.reviewed(
                        List.of(CvRecommendationFixture.create().build()));
            };
        }

        @Test
        void startReview_contactsInCv_sendsMarksInstead() {
            storeCv(CONTACTS_CV);

            reviewedAndRun();

            assertThat(model.reviewCalls())
                    .singleElement()
                    .extracting(CvReviewCall::cvText)
                    .asString()
                    .doesNotContain("alex@example.com", INVENTED_PHONE, "linkedin.com")
                    .contains("[email]", "[phone]", "[link]", "Senior Java Engineer at Example Systems AG");
        }

        @Test
        void startReview_providerLimitsTheKey_failsRateLimited() {
            model.thenReviewFails(ProviderFailure.RATE_LIMITED);

            Run run = reviewedAndRun();

            RunAssert.assertThat(run).hasStatus(RunStatus.FAILED).hasCvAdviceEnded(StopReason.RATE_LIMITED);
        }
    }

    @Nested
    class ByAgent {

        @BeforeEach
        void agentPrepares() {
            settings.save(AiSettingsFixture.create()
                    .withWorkers(StageWorker.API, StageWorker.AGENT)
                    .build());
        }

        @Test
        void startReview_isRefusedWithoutRun() {
            assertThatThrownBy(service::startReview)
                    .isInstanceOf(IllegalTransitionException.class)
                    .hasMessageContaining("/jobs");
            assertThat(runs.findStartedSince(RunStage.CV, Instant.EPOCH)).isEmpty();
        }

        @Test
        void startFit_isRefused() {
            String vacancyId = shortlisted().id();

            assertThatThrownBy(() -> service.startFit(vacancyId))
                    .isInstanceOf(IllegalTransitionException.class)
                    .hasMessageContaining("/jobs");
        }

        @Test
        void startAfterUpload_callsNoModel() {
            service.startAfterUpload();
            executor.runAll();

            assertThat(model.reviewCalls()).isEmpty();
            assertThat(runs.findStartedSince(RunStage.CV, Instant.EPOCH)).isEmpty();
        }

        @Test
        void availability_noKeyEither_namesTheAgent() {
            keys.delete(ProviderKind.ANTHROPIC);
            Cv cv = records.find().orElseThrow();

            assertThat(List.of(service.availability(AiTask.CV_REVIEW, cv), service.availability(AiTask.CV_FIT, cv)))
                    .extracting(AdviceAvailability::blockedBy)
                    .containsOnly(AdviceAvailability.Blocker.BY_AGENT);
        }

        @Test
        void reviewed_adviceStoredBefore_staysReadable() {
            CvReview stored = CvReviewFixture.create().build();
            records.save(CvFixture.create().withReview(stored).withVersion(0L).build());

            assertThat(service.reviewed().orElseThrow().review().review()).isEqualTo(stored);
        }
    }

    @Nested
    class SeparateSwitches {

        @Test
        void availability_reviewOff_leavesTheAdviceForAVacancy() {
            settings.save(AiSettingsFixture.create().withOff(AiTask.CV_REVIEW).build());
            Cv cv = records.find().orElseThrow();

            assertThat(service.availability(AiTask.CV_REVIEW, cv).blockedBy())
                    .isEqualTo(AdviceAvailability.Blocker.ADVICE_OFF);
            assertThat(service.availability(AiTask.CV_FIT, cv).blockedBy()).isNull();
        }

        @Test
        void availability_modelOfOneTaskNotOfTheKey_blocksThatAdviceAlone() {
            keys.delete(ProviderKind.ANTHROPIC);
            keys.save(ModelKeyFixture.create()
                    .withOffered(NOW, OfferedModelFixture.of(ModelTableFixture.SONNET, "Claude Sonnet 5.5", "sonnet"))
                    .build());
            settings.save(AiSettingsFixture.create()
                    .withModel(AiTask.CV_REVIEW, ModelTableFixture.OPUS, null)
                    .withModel(AiTask.CV_FIT, ModelTableFixture.SONNET, null)
                    .build());
            Cv cv = records.find().orElseThrow();

            assertThat(service.availability(AiTask.CV_REVIEW, cv))
                    .isEqualTo(
                            new AdviceAvailability(AdviceAvailability.Blocker.NO_MODEL, ProviderKind.ANTHROPIC, null));
            assertThat(service.availability(AiTask.CV_FIT, cv).blockedBy()).isNull();
        }

        @Test
        void availability_providerRemovedFromTheSettings_saysNoKey() {
            keys.delete(ProviderKind.ANTHROPIC);
            settings.save(AiSettingsFixture.create().build().without(ProviderKind.ANTHROPIC));
            Cv cv = records.find().orElseThrow();

            assertThat(List.of(service.availability(AiTask.CV_REVIEW, cv), service.availability(AiTask.CV_FIT, cv)))
                    .containsOnly(new AdviceAvailability(
                            AdviceAvailability.Blocker.KEY_MISSING, ProviderKind.ANTHROPIC, null));
        }

        @Test
        void availability_keyStoredAgainAfterTheRemoval_saysAdviceIsOff() {
            settings.save(AiSettingsFixture.create().build().without(ProviderKind.ANTHROPIC));
            Cv cv = records.find().orElseThrow();

            assertThat(List.of(service.availability(AiTask.CV_REVIEW, cv), service.availability(AiTask.CV_FIT, cv)))
                    .containsOnly(new AdviceAvailability(
                            AdviceAvailability.Blocker.ADVICE_OFF, ProviderKind.ANTHROPIC, null));
        }

        @Test
        void availability_openAiKeyAloneAndNothingSaved_asksForAModel() {
            keys.delete(ProviderKind.ANTHROPIC);
            keys.save(ModelKeyFixture.create().withProvider(ProviderKind.OPENAI).build());
            Cv cv = records.find().orElseThrow();

            assertThat(service.availability(AiTask.CV_REVIEW, cv))
                    .isEqualTo(new AdviceAvailability(AdviceAvailability.Blocker.NO_MODEL, ProviderKind.OPENAI, null));
        }

        @Test
        void availability_openAiKeyAloneAfterTheRemoval_asksAboutOpenAi() {
            keys.delete(ProviderKind.ANTHROPIC);
            keys.save(ModelKeyFixture.create().withProvider(ProviderKind.OPENAI).build());
            settings.save(AiSettingsFixture.create().build().without(ProviderKind.ANTHROPIC));
            Cv cv = records.find().orElseThrow();

            assertThat(service.availability(AiTask.CV_REVIEW, cv))
                    .isEqualTo(
                            new AdviceAvailability(AdviceAvailability.Blocker.ADVICE_OFF, ProviderKind.OPENAI, null));
        }

        @Test
        void startReview_evaluationByAgent_starts() {
            settings.save(AiSettingsFixture.create()
                    .withWorkers(StageWorker.AGENT, StageWorker.API)
                    .build());

            assertThat(service.startReview()).isNotBlank();
        }
    }

    @Nested
    class TierOfAdvice {

        private void offerOpus() {
            catalog.offers(List.of(
                    OfferedModelFixture.of(ModelTableFixture.SONNET, "Claude Sonnet 5.5", "sonnet")
                            .build(),
                    OfferedModelFixture.of(ModelTableFixture.OPUS, "Claude Opus 5.5", "opus")
                            .build()));
        }

        private void chooseTier(ModelTier tier) {
            AiSettingsFixture changed = AiSettingsFixture.create().withTier(tier);
            settings.find().map(AiSettings::version).ifPresent(changed::withVersion);
            settings.save(changed.build());
        }

        @ParameterizedTest
        @CsvSource({
            "ECONOMY, " + ModelTableFixture.SONNET,
            "BALANCED, " + ModelTableFixture.OPUS,
            "QUALITY, " + ModelTableFixture.OPUS
        })
        void startReview_autoTier_takesLargeModelOfTierAbove(ModelTier tier, String expected) {
            offerOpus();
            chooseTier(tier);

            Run run = reviewedAndRun();

            RunAssert.assertThat(run).isOk().hasCvAdviceTier(tier).hasCvAdviceModel(expected);
        }

        @ParameterizedTest
        @EnumSource(
                value = ModelTier.class,
                names = {"BALANCED", "QUALITY"})
        void startReview_keyWithoutOpus_fallsBackToSonnetOfQuality(ModelTier tier) {
            chooseTier(tier);

            Run run = reviewedAndRun();

            RunAssert.assertThat(run).isOk().hasCvAdviceModel(ModelTableFixture.SONNET);
        }

        @Test
        void startReview_economyAndNoModelOfItsList_namesEconomy() {
            chooseTier(ModelTier.ECONOMY);
            catalog.offers(List.of(OfferedModelFixture.of(ModelTableFixture.HAIKU, "Claude Haiku 5.5", "haiku")
                    .build()));

            Run run = reviewedAndRun();

            RunAssert.assertThat(run)
                    .hasCvAdviceEnded(StopReason.MODEL_UNAVAILABLE)
                    .hasErrors("No model of the tier economy is available to the key of Anthropic");
        }

        @Test
        void availability_balanced_estimatesAsQualityAndAboveEconomy() {
            chooseTier(ModelTier.QUALITY);
            BigDecimal quality = service.availability(
                            AiTask.CV_REVIEW, records.find().orElseThrow())
                    .estimateUsd();
            chooseTier(ModelTier.ECONOMY);
            BigDecimal economy = service.availability(
                            AiTask.CV_REVIEW, records.find().orElseThrow())
                    .estimateUsd();
            chooseTier(ModelTier.BALANCED);

            AdviceAvailability balanced =
                    service.availability(AiTask.CV_REVIEW, records.find().orElseThrow());

            assertThat(quality).isNotNull();
            assertThat(balanced.estimateUsd()).isEqualTo(quality).isNotEqualTo(economy);
        }

        @Test
        void availability_defaultTier_pricesAnswerWithThinkingOnOpus() {
            AdviceAvailability availability =
                    service.availability(AiTask.CV_REVIEW, records.find().orElseThrow());

            assertThat(availability.estimateUsd()).isEqualByComparingTo("0.18");
        }
    }

    @Nested
    @ExtendWith(OutputCaptureExtension.class)
    class Corrections {

        @Test
        void startReview_correctedTwice_logsEachWithoutText(CapturedOutput output) {
            CvRecommendationFixture invented = CvRecommendationFixture.create().withCvQuote(NOT_IN_CV);
            model.thenRecommends(invented.build())
                    .thenRecommends(invented.build())
                    .thenRecommends(invented.build());

            Run run = reviewedAndRun();

            assertThat(output)
                    .contains(
                            "CV advice run " + run.id() + ": correction 1 of at most 2 sent",
                            "CV advice run " + run.id() + ": correction 2 of at most 2 sent")
                    .doesNotContain(NOT_IN_CV);
        }

        @Test
        void startReview_answerTaken_logsNoCorrection(CapturedOutput output) {
            reviewedAndRun();

            assertThat(output).doesNotContain(": correction ");
        }

        @Test
        void startReview_quoteNotInCvOnce_handsItBackAndStoresTheCorrection() {
            model.thenRecommends(
                    CvRecommendationFixture.create().withCvQuote(NOT_IN_CV).build());

            reviewedAndRun();

            assertThat(model.reviewCalls().get(1).corrections())
                    .extracting(ModelCorrection::problem)
                    .containsExactly("recommendation 1: the CV quote is not in the CV");
            assertThat(storedReview().recommendations())
                    .containsExactly(CvRecommendationFixture.create().build());
        }

        @Test
        void startReview_quoteNotInCvThreeTimes_dropsItWithAnError() {
            CvRecommendationFixture invented = CvRecommendationFixture.create().withCvQuote(NOT_IN_CV);
            model.thenRecommends(
                            invented.build(), CvRecommendationFixture.create().build())
                    .thenRecommends(
                            invented.build(), CvRecommendationFixture.create().build())
                    .thenRecommends(
                            invented.build(), CvRecommendationFixture.create().build());

            Run run = reviewedAndRun();

            assertThat(model.reviewCalls()).hasSize(3);
            RunAssert.assertThat(run)
                    .hasStatus(RunStatus.OK)
                    .hasErrors("recommendation 1 dropped: the CV quote is not in the CV");
            assertThat(storedReview().recommendations())
                    .containsExactly(CvRecommendationFixture.create().build());
        }

        @Test
        void startReview_numberNotInCvOnce_handsItBackAndStoresTheCorrection() {
            model.thenRecommends(CvRecommendationFixture.create()
                    .withSuggestion(INVENTED_METRIC)
                    .build());

            reviewedAndRun();

            assertThat(model.reviewCalls().get(1).corrections())
                    .extracting(ModelCorrection::problem)
                    .containsExactly("recommendation 1: the suggestion states the number 40, which is not in the CV");
            assertThat(storedReview().recommendations())
                    .containsExactly(CvRecommendationFixture.create().build());
        }

        @Test
        void startReview_numberNotInCvThreeTimes_dropsIt() {
            CvRecommendationFixture invented = CvRecommendationFixture.create().withSuggestion(INVENTED_METRIC);
            model.thenRecommends(invented.build())
                    .thenRecommends(invented.build())
                    .thenRecommends(invented.build());

            Run run = reviewedAndRun();

            RunAssert.assertThat(run)
                    .hasErrors("recommendation 1 dropped: the suggestion states the number 40, which is not in the CV");
            assertThat(storedReview().recommendations()).isEmpty();
        }

        @Test
        void startReview_malformedThreeTimes_failsAsFault() {
            model.thenReviews(call -> FakeCvAdviceModel.malformedReview("no tool call"))
                    .thenReviews(call -> FakeCvAdviceModel.malformedReview("no tool call"))
                    .thenReviews(call -> FakeCvAdviceModel.malformedReview("no tool call"));

            Run run = reviewedAndRun();

            RunAssert.assertThat(run)
                    .hasFailedWith("The model gave no answer in the shape asked for: no tool call")
                    .hasCvAdviceEnded(StopReason.FAULT);
        }
    }

    @Nested
    class Interrupted {

        private Run abandoned;

        @BeforeEach
        void callLeftRunningWithLockFree() {
            abandoned = runs.insert(RunFixture.cvReview().startedAt(NOW).build());
        }

        @Test
        void review_runningWithLockFree_readsInterrupted() {
            Cv cv = records.find().orElseThrow();

            AdviceProgress progress = service.reviewed().orElseThrow().review().progress();

            assertThat(progress).isEqualTo(new AdviceProgress.Failed(abandoned.id(), StopReason.INTERRUPTED));
        }

        @Test
        void review_runningWithLockHeld_readsRunning() {
            lock.tryAcquire("general");
            Cv cv = records.find().orElseThrow();

            AdviceProgress progress = service.reviewed().orElseThrow().review().progress();

            assertThat(progress).isEqualTo(new AdviceProgress.Running(abandoned.id()));
        }

        @Test
        void review_callEndsBetweenReadAndLockCheck_readsItsEnd() {
            Cv cv = records.find().orElseThrow();
            CvAdviceService racing = serviceOver(new CallEndsAfterLatestRead(runs, clock));

            AdviceProgress progress = racing.reviewed().orElseThrow().review().progress();

            assertThat(progress).isEqualTo(new AdviceProgress.Failed(abandoned.id(), StopReason.FAULT));
        }

        @Test
        void reviewed_callEndsAfterCvRead_readsItsReview() {
            CvAdviceLock.Held held = lock.tryAcquire(CvAdviceRun.GENERAL).orElseThrow();
            CvAdviceService racing =
                    serviceOver(runs, fits, new CallEndsAfterCvRead(records, runs, abandoned.id(), held, clock));

            CvReviewView view = racing.reviewed().orElseThrow().review();

            assertThat(view.progress()).isEqualTo(new AdviceProgress.Idle());
            assertThat(view.review()).isNotNull();
        }

        @Test
        void reviewed_noCv_isEmpty() {
            records.delete(records.find().orElseThrow().version());

            assertThat(service.reviewed()).isEmpty();
        }

        @Test
        void startReview_afterAbandoned_closesItInterrupted() {
            service.startReview();

            RunAssert.assertThat(runs.get(abandoned.id()))
                    .hasStatus(RunStatus.FAILED)
                    .hasCvAdviceEnded(StopReason.INTERRUPTED);
        }
    }

    @Nested
    class AfterUpload {

        private List<Run> cvRuns() {
            return runs.findStartedSince(RunStage.CV, Instant.EPOCH);
        }

        @Test
        void startAfterUpload_keyOnAndText_startsOnUpload() {
            service.startAfterUpload();

            assertThat(cvRuns()).singleElement().extracting(Run::trigger).isEqualTo(RunTrigger.UPLOAD);
        }

        @Test
        void startAfterUpload_noKey_startsNothing() {
            keys.delete(ProviderKind.ANTHROPIC);

            service.startAfterUpload();

            assertThat(cvRuns()).isEmpty();
        }

        @Test
        void startAfterUpload_adviceOff_startsNothing() {
            settings.save(AiSettingsFixture.create().withCvAdvice(false).build());

            service.startAfterUpload();

            assertThat(cvRuns()).isEmpty();
        }

        @Test
        void startAfterUpload_noText_startsNothing() {
            storeCv(" ");

            service.startAfterUpload();

            assertThat(cvRuns()).isEmpty();
        }

        @Test
        void availability_noKey_isBlockedWithEstimate() {
            keys.delete(ProviderKind.ANTHROPIC);
            settings.save(
                    AiSettingsFixture.create().withTier(ModelTier.BALANCED).build());

            AdviceAvailability availability =
                    service.availability(AiTask.CV_REVIEW, records.find().orElseThrow());

            assertThat(availability.blockedBy()).isEqualTo(AdviceAvailability.Blocker.KEY_MISSING);
            assertThat(availability.estimateUsd()).isNotNull();
        }
    }

    @Nested
    @ExtendWith(OutputCaptureExtension.class)
    class ForVacancy {

        @Test
        void startFit_shortlisted_storesKeywordsAndRecommendations() {
            Vacancy vacancy = shortlisted();

            String runId = service.startFit(vacancy.id());
            executor.runAll();

            RunAssert.assertThat(runs.get(runId)).isOk().hasSource(vacancy.id());
            assertThat(fits.find(vacancy.id()))
                    .get()
                    .extracting(CvFitAdvice::keywords, CvFitAdvice::recommendations)
                    .containsExactly(
                            List.of(FitKeywordFixture.create().build()),
                            List.of(FitRecommendationFixture.create().build()));
        }

        @Test
        void startFit_vacancyNotInPrepare_refuses() {
            Vacancy rated = store(vacancies, VacancyFixture.create().decided(VacancyStatus.APPLIED));

            assertThatThrownBy(() -> service.startFit(rated.id()))
                    .isInstanceOf(IllegalTransitionException.class)
                    .hasMessage("Recommendations for a vacancy are written only in Prepare; status: Applied");
        }

        @Test
        void startFit_vacancyNotInPrepare_namesTheStatusInTheMainLanguage() {
            Vacancy rejected = store(vacancies, VacancyFixture.create().decided(VacancyStatus.REJECTED));

            assertThatThrownBy(() -> service.startFit(rejected.id()))
                    .isInstanceOfSatisfying(
                            IllegalTransitionException.class,
                            e -> assertThat(e.message().in(MainLanguage.RU))
                                    .isEqualTo(
                                            "Рекомендации под вакансию пишутся только на этапе «Подготовка»; статус: Отклонена"));
        }

        @Test
        void startFit_keywordQuoteNotInVacancyThreeTimes_dropsTheKeyword(CapturedOutput output) {
            Vacancy vacancy = shortlisted();
            List<FitKeyword> invented = List.of(
                    FitKeywordFixture.create().withVacancyQuote(NOT_IN_CV).build());
            List<FitRecommendation> kept =
                    List.of(FitRecommendationFixture.create().build());
            model.thenFits(invented, kept).thenFits(invented, kept).thenFits(invented, kept);

            String runId = service.startFit(vacancy.id());
            executor.runAll();

            RunAssert.assertThat(runs.get(runId))
                    .hasErrors("keyword 1 dropped: the vacancy quote is not in the vacancy");
            assertThat(output)
                    .contains("CV advice run " + runId + ": correction 2 of at most 2 sent")
                    .doesNotContain(NOT_IN_CV);
            assertThat(fits.find(vacancy.id()))
                    .get()
                    .extracting(CvFitAdvice::keywords)
                    .asList()
                    .isEmpty();
        }

        @Test
        void fit_callEndsBetweenRunAndFitReads_readsRunningWithTheFit() {
            Vacancy vacancy = shortlisted();
            Run going =
                    runs.insert(RunFixture.cvFit(vacancy.id()).startedAt(NOW).build());
            CvAdviceLock.Held held = lock.tryAcquire(vacancy.id()).orElseThrow();
            CvAdviceService racing = serviceOver(runs, new CallEndsOnFitRead(fits, runs, going.id(), held, clock));

            CvFitView view = racing.fit(vacancy.id()).orElseThrow();

            assertThat(view.progress()).isEqualTo(new AdviceProgress.Running(going.id()));
            assertThat(view.fit()).isNotNull();
        }
    }

    private static final class CallEndsOnFitRead extends ForwardingCvFitRepository {

        private final CvFitRepository delegate;
        private final RunRepository runs;
        private final String runId;
        private final CvAdviceLock.Held held;
        private final MutableClock clock;

        CallEndsOnFitRead(
                CvFitRepository delegate,
                RunRepository runs,
                String runId,
                CvAdviceLock.Held held,
                MutableClock clock) {
            super(delegate);
            this.delegate = delegate;
            this.runs = runs;
            this.runId = runId;
            this.held = held;
            this.clock = clock;
        }

        @Override
        public Optional<CvFitAdvice> find(String vacancyId) {
            Run going = runs.findById(runId).orElseThrow();
            if (going.status() == RunStatus.RUNNING) {
                delegate.save(CvFitAdviceFixture.create()
                        .withVacancyId(vacancyId)
                        .withRunId(runId)
                        .withAt(clock.instant())
                        .build());
                going.end(StopReason.DONE, null, clock.instant());
                runs.update(going);
                held.release();
            }
            return delegate.find(vacancyId);
        }
    }

    private static final class CallEndsAfterCvRead extends ForwardingCvRepository {

        private final CvRepository delegate;
        private final RunRepository runs;
        private final String runId;
        private final CvAdviceLock.Held held;
        private final MutableClock clock;

        CallEndsAfterCvRead(
                CvRepository delegate, RunRepository runs, String runId, CvAdviceLock.Held held, MutableClock clock) {
            super(delegate);
            this.delegate = delegate;
            this.runs = runs;
            this.runId = runId;
            this.held = held;
            this.clock = clock;
        }

        @Override
        public Optional<Cv> find() {
            Optional<Cv> read = delegate.find();
            Run going = runs.findById(runId).orElseThrow();
            if (going.status() == RunStatus.RUNNING) {
                Cv stored = delegate.find().orElseThrow();
                delegate.save(stored.withReview(CvReviewFixture.create()
                        .withRunId(runId)
                        .withAt(clock.instant())
                        .build()));
                going.end(StopReason.DONE, null, clock.instant());
                runs.update(going);
                held.release();
            }
            return read;
        }
    }

    private static final class CallEndsAfterLatestRead extends ForwardingRunRepository {

        private final RunRepository delegate;
        private final MutableClock clock;

        CallEndsAfterLatestRead(RunRepository delegate, MutableClock clock) {
            super(delegate);
            this.delegate = delegate;
            this.clock = clock;
        }

        @Override
        public Optional<Run> findLatest(RunStage stage, String source) {
            Optional<Run> read = delegate.findLatest(stage, source);
            read.filter(run -> run.status() == RunStatus.RUNNING).ifPresent(this::endCall);
            return read;
        }

        private void endCall(Run stale) {
            Run current = delegate.findById(stale.id()).orElseThrow();
            current.end(StopReason.FAULT, "provider answered 500", clock.instant());
            delegate.update(current);
        }
    }
}
