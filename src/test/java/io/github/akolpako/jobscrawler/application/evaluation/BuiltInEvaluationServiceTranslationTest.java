package io.github.akolpako.jobscrawler.application.evaluation;

import static io.github.akolpako.jobscrawler.application.fake.FakeEvaluationModel.noTranslation;
import static io.github.akolpako.jobscrawler.application.fake.FakeEvaluationModel.rated;
import static io.github.akolpako.jobscrawler.application.fake.StoredVacancies.store;
import static io.github.akolpako.jobscrawler.domain.fixture.ModelRefFixture.anthropic;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.tuple;

import io.github.akolpako.jobscrawler.application.fake.FakeEvaluationModel;
import io.github.akolpako.jobscrawler.application.port.in.evaluation.GuidePart;
import io.github.akolpako.jobscrawler.application.port.in.evaluation.RatingSubmission;
import io.github.akolpako.jobscrawler.application.port.out.evaluation.RatingCall;
import io.github.akolpako.jobscrawler.application.port.out.evaluation.RatingReply;
import io.github.akolpako.jobscrawler.application.port.out.evaluation.TranslationCall;
import io.github.akolpako.jobscrawler.application.port.out.evaluation.TranslationReply;
import io.github.akolpako.jobscrawler.application.port.out.model.ProviderFailure;
import io.github.akolpako.jobscrawler.domain.assertion.RunAssert;
import io.github.akolpako.jobscrawler.domain.assertion.VacancyAssert;
import io.github.akolpako.jobscrawler.domain.evaluation.RatingRejection;
import io.github.akolpako.jobscrawler.domain.evaluation.RatingVerdict;
import io.github.akolpako.jobscrawler.domain.fixture.AiSettingsFixture;
import io.github.akolpako.jobscrawler.domain.fixture.Journey;
import io.github.akolpako.jobscrawler.domain.fixture.ModelTableFixture;
import io.github.akolpako.jobscrawler.domain.fixture.SettingsFixture;
import io.github.akolpako.jobscrawler.domain.fixture.VacancyFixture;
import io.github.akolpako.jobscrawler.domain.run.BuiltInCounters;
import io.github.akolpako.jobscrawler.domain.run.ModelUsage;
import io.github.akolpako.jobscrawler.domain.run.Run;
import io.github.akolpako.jobscrawler.domain.run.RunStatus;
import io.github.akolpako.jobscrawler.domain.run.StopReason;
import io.github.akolpako.jobscrawler.domain.shared.MainLanguage;
import io.github.akolpako.jobscrawler.domain.vacancy.Translation;
import io.github.akolpako.jobscrawler.domain.vacancy.Vacancy;
import io.github.akolpako.jobscrawler.domain.vacancy.VacancyStatus;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

class BuiltInEvaluationServiceTranslationTest extends BuiltInHarness {

    private static final BuiltInCounters ONE_RATED_UNTRANSLATED = new BuiltInCounters(1, 0, 0, 1, 0, 0, 0, 0, 0, 1);
    private static final BuiltInCounters ONE_RATED_TRANSLATION_SKIPPED =
            new BuiltInCounters(1, 0, 0, 1, 0, 0, 0, 0, 1, 1);
    private static final BuiltInCounters ONE_RATED_TRANSLATED = new BuiltInCounters(1, 0, 0, 1, 0, 0, 0, 1, 0, 1);
    private static final String TRANSLATED_ID = "vacancy-translated";

    private static RatingReply rejectingAll(RatingCall call) {
        return rated(call.batch().vacancies().stream()
                .map(vacancy -> new RatingSubmission(vacancy.id(), new RatingRejection("level", VacancyFixture.TEXT)))
                .toList());
    }

    private static TranslationReply summarised(TranslationCall call) {
        return new TranslationReply.Translated("de", "Java.", FakeEvaluationModel.USAGE);
    }

    @Nested
    class TurnedOn {

        @Test
        void run_ratedVacancy_savesTranslation() {
            Run run = startedAndRun();

            VacancyAssert.assertThat(vacancies.get(first))
                    .hasTranslation(new Translation("de", MainLanguage.EN, "[en] " + VacancyFixture.TEXT, NOW));
            RunAssert.assertThat(run).isOk().hasStopReason(StopReason.DONE).hasStepCounters(ONE_RATED_TRANSLATED);
        }

        @Test
        void run_translationCall_carriesSmallModelGuideMainLanguageAndText() {
            mainSettings.save(
                    SettingsFixture.create().withLanguage(MainLanguage.RU).build());

            startedAndRun();

            assertThat(model.translationCalls()).singleElement().satisfies(call -> {
                assertThat(call.target().model()).isEqualTo(ModelTableFixture.HAIKU);
                assertThat(call.guide()).isEqualTo(new EvaluationGuides().part(GuidePart.TRANSLATION));
                assertThat(call.language()).isEqualTo(MainLanguage.RU);
                assertThat(call.text()).isEqualTo(VacancyFixture.TEXT);
            });
        }

        @Test
        void run_textInMainLanguage_marksItWithoutText() {
            model.thenTranslates(FakeEvaluationModel::inTargetLanguage);

            Run run = startedAndRun();

            VacancyAssert.assertThat(vacancies.get(first))
                    .hasTranslation(new Translation("en", MainLanguage.EN, null, NOW));
            RunAssert.assertThat(run).hasStepCounters(ONE_RATED_TRANSLATED);
        }

        @Test
        void run_translationCall_addsItsUsageToSmallModel() {
            Run run = startedAndRun();

            assertThat(run.builtIn().orElseThrow().usage())
                    .extracting(ModelUsage::model, ModelUsage::tokens)
                    .containsExactly(
                            tuple(
                                    anthropic(ModelTableFixture.HAIKU),
                                    FakeEvaluationModel.USAGE.plus(FakeEvaluationModel.USAGE)),
                            tuple(anthropic(ModelTableFixture.SONNET), FakeEvaluationModel.USAGE));
        }
    }

    @Nested
    class CorrectionFails {

        private Vacancy second;

        @BeforeEach
        void firstAnswerRatesOneOfTwo() {
            second = store(vacancies, journeys.discovered(NOW).fetched());
            model.thenRates(call -> rated(List.of(new RatingSubmission(
                            first.id(), new RatingVerdict(List.of(1), List.of(), List.of(), "Fits")))))
                    .thenRatingFails(ProviderFailure.RATE_LIMITED);
        }

        @Test
        void run_ratingStoredBeforeTheFailure_isTranslated() {
            Run run = startedAndRun();

            VacancyAssert.assertThat(vacancies.get(first))
                    .hasStatus(VacancyStatus.NEW)
                    .hasTranslation(new Translation("de", MainLanguage.EN, "[en] " + VacancyFixture.TEXT, NOW));
            VacancyAssert.assertThat(vacancies.get(second)).hasStatus(VacancyStatus.PASSED);
            RunAssert.assertThat(run).hasFailedWith("Task rating, Anthropic: Anthropic answered with RATE_LIMITED");
        }

        @Test
        void run_translationFailsToo_endsWithTheFailureOfTheRating() {
            model.thenTranslationFails(ProviderFailure.UNAVAILABLE);

            Run run = startedAndRun();

            RunAssert.assertThat(run).hasStatus(RunStatus.FAILED).hasStopReason(StopReason.RATE_LIMITED);
            assertThat(run.errors())
                    .containsExactly(
                            "Task translation is off for the rest of the run: Anthropic answered with UNAVAILABLE",
                            "Task rating, Anthropic: Anthropic answered with RATE_LIMITED");
        }
    }

    @Nested
    class TurnedOff {

        @Test
        void run_translateOff_makesNoCallAndSavesNothing() {
            settings.save(AiSettingsFixture.create().withTranslate(false).build());

            Run run = startedAndRun();

            assertThat(model.translationCalls()).isEmpty();
            VacancyAssert.assertThat(vacancies.get(first)).hasTranslation(null);
            RunAssert.assertThat(run).isOk().hasStepCounters(ONE_RATED_UNTRANSLATED);
        }
    }

    @Nested
    class NotTranslated {

        @Test
        void run_ratingRejects_translatesNothing() {
            model.thenRates(BuiltInEvaluationServiceTranslationTest::rejectingAll);

            startedAndRun();

            assertThat(model.translationCalls()).isEmpty();
        }

        @Test
        void run_vacancyWithTranslation_keepsIt() {
            Translation german = new Translation("en", MainLanguage.DE, "Wir bauen Zahlungssysteme.", NOW);
            Vacancy translated = store(
                    vacancies,
                    VacancyFixture.create()
                            .withId(TRANSLATED_ID)
                            .passed(Journey.CRITERIA.version())
                            .withTranslation(german));

            startedAndRun();

            assertThat(model.translationCalls()).hasSize(1);
            VacancyAssert.assertThat(vacancies.get(translated)).hasTranslation(german);
        }
    }

    @Nested
    class Failures {

        @Test
        void run_modelGivesNoTranslation_notesItAndEndsDone() {
            model.thenTranslates(call -> noTranslation("You ended your turn (end_turn) without calling the tool"));

            Run run = startedAndRun();

            RunAssert.assertThat(run)
                    .hasStatus(RunStatus.OK)
                    .hasStopReason(StopReason.DONE)
                    .hasStepCounters(ONE_RATED_TRANSLATION_SKIPPED);
            assertThat(run.errors()).singleElement().asString().startsWith("No translation of " + first.id());
            VacancyAssert.assertThat(vacancies.get(first)).hasTranslation(null);
        }

        @Test
        void run_serverRefusesSummary_notesRefusal() {
            model.thenTranslates(BuiltInEvaluationServiceTranslationTest::summarised);

            Run run = startedAndRun();

            RunAssert.assertThat(run).hasStatus(RunStatus.OK).hasStepCounters(ONE_RATED_TRANSLATION_SKIPPED);
            assertThat(run.errors()).singleElement().asString().startsWith("No translation of " + first.id());
            VacancyAssert.assertThat(vacancies.get(first)).hasTranslation(null);
        }

        @Test
        void run_textTooLarge_notesItAndEndsDone() {
            model.thenTranslationFails(ProviderFailure.TOO_LARGE);

            Run run = startedAndRun();

            RunAssert.assertThat(run).hasStatus(RunStatus.OK).hasStopReason(StopReason.DONE);
            assertThat(run.errors()).singleElement().asString().startsWith("No translation of " + first.id());
        }

        @Test
        void run_providerFailsOnTranslation_turnsItOffForRun() {
            Vacancy second = store(vacancies, journeys.discovered(NOW).fetched());
            model.thenTranslationFails(ProviderFailure.KEY_REJECTED);

            Run run = startedAndRun();

            assertThat(model.translationCalls()).hasSize(1);
            RunAssert.assertThat(run)
                    .hasStatus(RunStatus.OK)
                    .hasStopReason(StopReason.DONE)
                    .hasStepCounters(new BuiltInCounters(2, 0, 0, 2, 0, 0, 0, 0, 2, 2));
            assertThat(run.errors())
                    .containsExactly(
                            "Task translation is off for the rest of the run: Anthropic answered with KEY_REJECTED");
            assertThat(List.of(vacancies.get(first), vacancies.get(second)))
                    .extracting(Vacancy::status)
                    .containsOnly(VacancyStatus.NEW);
        }
    }

    @Nested
    class SecondVacancy {

        @Test
        void run_twoRated_translatesEach() {
            Vacancy second = store(vacancies, journeys.discovered(NOW).fetched());

            Run run = startedAndRun();

            assertThat(model.translationCalls()).hasSize(2);
            RunAssert.assertThat(run).hasStepCounters(new BuiltInCounters(2, 0, 0, 2, 0, 0, 0, 2, 0, 2));
            assertThat(List.of(vacancies.get(first), vacancies.get(second)))
                    .extracting(Vacancy::translation)
                    .doesNotContainNull();
        }
    }
}
