package io.github.akolpako.jobscrawler.application.evaluation;

import static io.github.akolpako.jobscrawler.application.fake.FakeEvaluationModel.flaggedBrief;
import static io.github.akolpako.jobscrawler.application.fake.FakeEvaluationModel.malformedRating;
import static io.github.akolpako.jobscrawler.application.fake.FakeEvaluationModel.noBrief;
import static io.github.akolpako.jobscrawler.application.fake.FakeEvaluationModel.plainBrief;
import static io.github.akolpako.jobscrawler.application.fake.FakeEvaluationModel.rated;
import static io.github.akolpako.jobscrawler.application.fake.FakeEvaluationModel.refusedBrief;
import static io.github.akolpako.jobscrawler.application.fake.FakeEvaluationModel.refusedBriefAfterSearch;
import static io.github.akolpako.jobscrawler.application.fake.StoredVacancies.store;
import static io.github.akolpako.jobscrawler.domain.fixture.ModelRefFixture.anthropic;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.tuple;

import io.github.akolpako.jobscrawler.adapter.out.model.ReadRatings;
import io.github.akolpako.jobscrawler.application.fake.FakeEvaluationModel;
import io.github.akolpako.jobscrawler.application.fake.FakeModelTables;
import io.github.akolpako.jobscrawler.application.port.in.evaluation.Batch;
import io.github.akolpako.jobscrawler.application.port.in.evaluation.EvaluationStage;
import io.github.akolpako.jobscrawler.application.port.in.evaluation.GuidePart;
import io.github.akolpako.jobscrawler.application.port.in.evaluation.RatingSubmission;
import io.github.akolpako.jobscrawler.application.port.out.evaluation.BriefCall;
import io.github.akolpako.jobscrawler.application.port.out.evaluation.BriefReply;
import io.github.akolpako.jobscrawler.application.port.out.evaluation.CallError;
import io.github.akolpako.jobscrawler.application.port.out.evaluation.CallErrorKind;
import io.github.akolpako.jobscrawler.application.port.out.evaluation.FilterCall;
import io.github.akolpako.jobscrawler.application.port.out.evaluation.FilterReply;
import io.github.akolpako.jobscrawler.application.port.out.evaluation.InvalidPart;
import io.github.akolpako.jobscrawler.application.port.out.evaluation.ModelCorrection;
import io.github.akolpako.jobscrawler.application.port.out.evaluation.RatingCall;
import io.github.akolpako.jobscrawler.application.port.out.evaluation.RatingReply;
import io.github.akolpako.jobscrawler.application.port.out.model.ProviderFailure;
import io.github.akolpako.jobscrawler.domain.assertion.RunAssert;
import io.github.akolpako.jobscrawler.domain.assertion.VacancyAssert;
import io.github.akolpako.jobscrawler.domain.company.Company;
import io.github.akolpako.jobscrawler.domain.evaluation.Finding;
import io.github.akolpako.jobscrawler.domain.evaluation.MinusQuote;
import io.github.akolpako.jobscrawler.domain.evaluation.Rating;
import io.github.akolpako.jobscrawler.domain.evaluation.RatingRejection;
import io.github.akolpako.jobscrawler.domain.evaluation.RatingVerdict;
import io.github.akolpako.jobscrawler.domain.evaluation.Score;
import io.github.akolpako.jobscrawler.domain.fixture.AiSettingsFixture;
import io.github.akolpako.jobscrawler.domain.fixture.CompanyFixture;
import io.github.akolpako.jobscrawler.domain.fixture.FilterResultFixture;
import io.github.akolpako.jobscrawler.domain.fixture.Journey;
import io.github.akolpako.jobscrawler.domain.fixture.ModelKeyFixture;
import io.github.akolpako.jobscrawler.domain.fixture.ModelRefFixture;
import io.github.akolpako.jobscrawler.domain.fixture.ModelTableFixture;
import io.github.akolpako.jobscrawler.domain.fixture.OfferedModelFixture;
import io.github.akolpako.jobscrawler.domain.fixture.VacancyFixture;
import io.github.akolpako.jobscrawler.domain.model.AiTask;
import io.github.akolpako.jobscrawler.domain.model.Effort;
import io.github.akolpako.jobscrawler.domain.model.ModelRef;
import io.github.akolpako.jobscrawler.domain.model.ModelTier;
import io.github.akolpako.jobscrawler.domain.model.OfferedModel;
import io.github.akolpako.jobscrawler.domain.model.ProviderKind;
import io.github.akolpako.jobscrawler.domain.model.TaskChoice;
import io.github.akolpako.jobscrawler.domain.model.TaskProblem;
import io.github.akolpako.jobscrawler.domain.model.TokenUsage;
import io.github.akolpako.jobscrawler.domain.run.BuiltInCounters;
import io.github.akolpako.jobscrawler.domain.run.ModelUsage;
import io.github.akolpako.jobscrawler.domain.run.RefusedVacancy;
import io.github.akolpako.jobscrawler.domain.run.Run;
import io.github.akolpako.jobscrawler.domain.run.RunMark;
import io.github.akolpako.jobscrawler.domain.run.RunStage;
import io.github.akolpako.jobscrawler.domain.run.RunStatus;
import io.github.akolpako.jobscrawler.domain.run.StopReason;
import io.github.akolpako.jobscrawler.domain.vacancy.Vacancy;
import io.github.akolpako.jobscrawler.domain.vacancy.VacancyStatus;
import java.math.BigDecimal;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.List;
import java.util.stream.Collectors;
import java.util.stream.IntStream;
import org.assertj.core.api.InstanceOfAssertFactories;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;

class BuiltInEvaluationServiceRatingTest extends BuiltInHarness {

    private static final String COMPANY = "Example Post AG";
    private static final YearMonth TWO_MONTHS_AGO = YearMonth.of(2026, 10);
    private static final YearMonth TWO_YEARS_AGO = YearMonth.of(2024, 10);
    private static final Score PLUS_ONE = new Score(2, 63);

    private static final String COMPANY_ID = "c1";

    private Vacancy posting;

    @BeforeEach
    void companyAndItsVacancy() {
        companies.insert(
                CompanyFixture.create().unsaved().withAliases("Example Post").build());
        posting = store(
                vacancies,
                journeys.discovered("Senior Software Engineer", COMPANY_ID, COMPANY, NOW)
                        .fetched());
    }

    private Company storedCompany() {
        return companies.findById(COMPANY_ID).orElseThrow();
    }

    private static RatingReply rejectingFirstWithQuoteNotInText(RatingCall call) {
        List<Vacancy> batch = call.batch().vacancies();
        return rated(IntStream.range(0, batch.size())
                .mapToObj(i -> i == 0
                        ? new RatingSubmission(batch.get(i).id(), new RatingRejection("level", "Not in the text"))
                        : new RatingSubmission(
                                batch.get(i).id(), new RatingVerdict(List.of(1), List.of(), List.of(), "Fits")))
                .toList());
    }

    private static List<RatingSubmission> fitting(Batch batch) {
        return batch.vacancies().stream()
                .map(vacancy ->
                        new RatingSubmission(vacancy.id(), new RatingVerdict(List.of(1), List.of(), List.of(), "Fits")))
                .toList();
    }

    private static RatingReply allRed(RatingCall call) {
        return rated(call.batch().vacancies().stream()
                .map(vacancy -> new RatingSubmission(
                        vacancy.id(), new RatingVerdict(List.of(), List.of(2, 4), List.of(), "Consulting")))
                .toList());
    }

    private static String summaryMissing(Vacancy vacancy) {
        return "Vacancy " + vacancy.id() + ": The field summary is missing. A rating needs one line in English on"
                + " what the job is and why it fits or not";
    }

    private static RatingReply summaryMissingFor(Vacancy invalid, RatingCall call) {
        return rated(
                fitting(call.batch()).stream()
                        .filter(rating -> !rating.vacancyId().equals(invalid.id()))
                        .toList(),
                List.of(new InvalidPart(invalid.id(), summaryMissing(invalid))));
    }

    private static RatingReply ratingOnly(Vacancy vacancy, RatingCall call) {
        return rated(fitting(call.batch()).stream()
                .filter(rating -> rating.vacancyId().equals(vacancy.id()))
                .toList());
    }

    private static RatingReply judging(String verdict, String reject, RatingCall call) {
        return ReadRatings.read(
                call,
                call.batch().vacancies().stream()
                        .map(vacancy -> "{\"vacancyId\": \"" + vacancy.id()
                                + "\", \"verdict\": \"" + verdict
                                + "\", \"plus\": [1], \"minus\": [], \"summary\": \"Fits\", \"reject\": " + reject
                                + "}")
                        .collect(Collectors.joining(", ", "{\"ratings\": [", "]}")));
    }

    private static final String FOUND_WITHOUT_NUMBERS =
            "\"summary\": \"Only the first plus applies\", \"plusFound\": [{\"n\": 1, \"words\": \"Staff scope\"}],"
                    + " \"minusFound\": []";
    private static final String FOUND_WITH_NUMBERS = "\"plus\": [1], \"minus\": [], " + FOUND_WITHOUT_NUMBERS;
    private static final String NOTHING_APPLIES = "\"plus\": [], \"minus\": [], \"summary\": \"Nothing applies\"";

    private static final String REJECTED_IN_WORDS =
            "\"plus\": [], \"minus\": [], \"summary\": \"Rejected: Level fails\", \"minusQuotes\": []";

    private static final String FILLER = "\"plus\": [1], \"minus\": [], \"summary\": \"placeholder\"";
    private static final String FITS = "\"plus\": [1], \"minus\": [], \"summary\": \"Staff role that fits\"";

    private static final int GERMAN_MINUS = 3;
    private static final String UNQUOTED = "\"plus\": [1, 2], \"minus\": [3], \"summary\": \"Asks for German\"";
    private static final String UNQUOTED_LATER =
            "\"plus\": [1, 2], \"minus\": [3], \"summary\": \"Still no quote\", \"minusQuotes\": []";
    private static final String QUOTED = UNQUOTED + ", \"minusQuotes\": [{\"n\": 3, \"quote\": \"German is a plus.\"}]";
    private static final String MADE_UP = UNQUOTED + ", \"minusQuotes\": [{\"n\": 3, \"quote\": \"Not in the text\"}]";
    private static final String NO_WORDS = "\"plus\": [1, 2], \"minus\": [3], \"summary\": \"Not shown in words\","
            + " \"minusQuotes\": [{\"n\": 3, \"quote\": \"\"}]";
    private static final String UNMARKED = FITS + ", \"minusFound\": [{\"n\": 3, \"words\": \"German needed\"}]";
    private static final String MARKED = "\"plus\": [1], \"minus\": [3], \"summary\": \"Asks for German\","
            + " \"minusFound\": [{\"n\": 3, \"words\": \"German needed\"}],"
            + " \"minusQuotes\": [{\"n\": 3, \"quote\": \"\"}]";
    private static final String SEVERAL_UNMARKED = "\"plus\": [1], \"minus\": [3], \"summary\": \"Asks for German\","
            + " \"plusFound\": [{\"n\": 2, \"words\": \"Java\"}, {\"n\": 1, \"words\": \"Staff scope\"}],"
            + " \"minusFound\": [{\"n\": 99, \"words\": \"Agency\"}, {\"n\": 3, \"words\": \"German needed\"}],"
            + " \"minusQuotes\": [{\"n\": 4, \"quote\": \"Agency.\"}, {\"n\": 3, \"quote\": \"German is a plus.\"}]";
    private static final String FILLER_AND_UNMARKED =
            FILLER + ", \"minusFound\": [{\"n\": 3, \"words\": \"German needed\"}]";
    private static final String UNKNOWN_AND_UNMARKED = "\"plus\": [1, 99], \"minus\": [], \"summary\": \"Fits\","
            + " \"minusFound\": [{\"n\": 3, \"words\": \"German needed\"}]";
    private static final String EMPTY_SUMMARY_AND_UNMARKED =
            "\"plus\": [1], \"minus\": [], \"summary\": \"\", \"minusFound\": [{\"n\": 3, \"words\": \"German needed\"}]";
    private static final TokenUsage EXPENSIVE = new TokenUsage(100_000, 0, 0, 0, 0);

    private static RatingReply expensive(RatingReply reply) {
        return costing(reply, EXPENSIVE);
    }

    private static RatingReply costing(RatingReply reply, TokenUsage usage) {
        RatingReply.Answered answered = (RatingReply.Answered) reply;
        return new RatingReply.Answered(
                answered.ratings(),
                usage,
                answered.answer(),
                answered.invalid(),
                answered.unquoted(),
                answered.trimmed(),
                answered.stopReason(),
                answered.unnamed());
    }

    private static String quoteMissing(Vacancy vacancy) {
        return "Vacancy " + vacancy.id() + ": The field minusQuotes has no entry for the numbers [3] of minus. Give the"
                + " rating again with one entry for every number in minus: a short quote copied character for character"
                + " from the text, or an empty quote when the text does not show the minus in words. Never make a quote"
                + " up and never give a loosely related sentence";
    }

    private static String ratingJson(Vacancy vacancy, String fields) {
        return ratingJson(vacancy.id(), fields);
    }

    private static String ratingJson(String vacancyId, String fields) {
        return "{\"vacancyId\": \"" + vacancyId + "\", \"verdict\": \"rate\", " + fields + "}";
    }

    private static String withoutVerdict(Vacancy vacancy, String fields) {
        return "{\"vacancyId\": \"" + vacancy.id() + "\", " + fields + "}";
    }

    private static String rejectionJson(Vacancy vacancy) {
        return "{\"vacancyId\": \"" + vacancy.id() + "\", \"verdict\": \"reject\", \"plus\": [], \"minus\": [],"
                + " \"summary\": \"\", \"minusQuotes\": [],"
                + " \"reject\": {\"criterion\": \"level\", \"quote\": \"German is a plus.\"}}";
    }

    private static String verdictMissing(Vacancy vacancy) {
        return "Vacancy " + vacancy.id() + ": The field verdict is missing. To reject the vacancy, send verdict"
                + " \"reject\" with a complete reject: the key of the hard rule that fails as criterion and a quote"
                + " copied from the vacancy, with plus and minus [] and an empty summary. To rate it, send verdict"
                + " \"rate\" with reject null, with plus, minus and a summary. The summary never tells a rejection";
    }

    private static RatingReply answering(RatingCall call, String... ratings) {
        return ReadRatings.read(call, "{\"ratings\": [" + String.join(", ", ratings) + "]}");
    }

    private static String numbersMissing(Vacancy vacancy) {
        return "Vacancy " + vacancy.id()
                + ": The fields plus and minus are missing. Every rating gives plus and minus: the numbers"
                + " of the rules that apply, [] when none does; only these numbers make the score";
    }

    private static String emptySummaryAndUnmarked(Vacancy vacancy) {
        return "Vacancy " + vacancy.id() + ": The rating has 2 faults; correct all of them in one answer: (1) The"
                + " field summary is empty. A rating needs one line in English on what the job is and why it fits or"
                + " not; (2) minusFound names the numbers [3], which are not in minus. A number goes into plus or minus first; plusFound, minusFound and minusQuotes only add to it. If the rule of a number applies, put the number into plus or minus; if it does not, remove the entry";
    }

    private static String fillerSummary(Vacancy vacancy) {
        return "Vacancy " + vacancy.id() + ": The field summary is a filler, not a summary. A rating needs one line in"
                + " English on what the job is and why it fits or not";
    }

    private String storedSummary(Vacancy vacancy) {
        return storedRating(vacancy).summary();
    }

    private Rating storedRating(Vacancy vacancy) {
        return vacancies.get(vacancy).evaluation().findRating().orElseThrow();
    }

    private static FilterReply passingAt(FilterCall call, TokenUsage usage) {
        return new FilterReply.Answered(
                call.batch().vacancies().stream().map(FakeEvaluationModel::pass).toList(), List.of(), usage, "answer");
    }

    @Nested
    class MinusQuotes {

        @Test
        void run_minusWithoutQuoteEntry_asksAgainForThatVacancyAloneAndStoresItsQuote() {
            model.thenRates(call -> answering(call, ratingJson(posting, UNQUOTED), ratingJson(first, FITS)))
                    .thenRates(call -> answering(call, ratingJson(posting, QUOTED)));

            Run run = startedAndRun();

            assertThat(model.ratingCalls()).hasSize(2);
            assertThat(model.ratingCalls().get(1).corrections())
                    .singleElement()
                    .extracting(ModelCorrection::problem, ModelCorrection::only)
                    .containsExactly(quoteMissing(posting), "the vacancies [" + posting.id() + "]");
            assertThat(storedRating(posting).minusQuotes())
                    .containsExactly(new MinusQuote(GERMAN_MINUS, "German is a plus."));
            assertThat(storedSummary(first)).isEqualTo("Staff role that fits");
            RunAssert.assertThat(run).hasRefused().hasErrors();
        }

        @Test
        void run_minusWithEmptyQuote_storesItAtOnceWithoutQuote() {
            model.thenRates(call -> answering(call, ratingJson(posting, NO_WORDS), ratingJson(first, FITS)));

            startedAndRun();

            assertThat(model.ratingCalls()).hasSize(1);
            assertThat(storedRating(posting))
                    .extracting(Rating::summary, Rating::minus, Rating::minusQuotes, Rating::missedQuotes)
                    .containsExactly("Not shown in words", List.of(GERMAN_MINUS), List.of(), List.of());
        }

        @Test
        void run_quoteNotInText_isDroppedWithoutCorrection() {
            model.thenRates(call -> answering(call, ratingJson(posting, MADE_UP), ratingJson(first, FITS)));

            startedAndRun();

            assertThat(model.ratingCalls()).hasSize(1);
            assertThat(storedRating(posting).minusQuotes()).isEmpty();
            assertThat(storedRating(posting).missedQuotes())
                    .containsExactly(new MinusQuote(GERMAN_MINUS, "Not in the text"));
        }

        @Test
        void run_minusNeverGetsAQuoteEntry_storesTheLatestRatingUnquoted() {
            model.thenRates(call -> answering(call, ratingJson(posting, UNQUOTED), ratingJson(first, FITS)))
                    .thenRates(call -> answering(call, ratingJson(posting, UNQUOTED)))
                    .thenRates(call -> answering(call, ratingJson(posting, UNQUOTED_LATER)));

            Run run = startedAndRun();

            assertThat(model.ratingCalls()).hasSize(3);
            assertThat(storedRating(posting))
                    .extracting(Rating::summary, Rating::minus, Rating::minusQuotes, Rating::missedQuotes)
                    .containsExactly("Still no quote", List.of(GERMAN_MINUS), List.of(), List.of());
            RunAssert.assertThat(run).hasRefused().hasErrors();
        }

        @Test
        void run_correctionsNotUsable_storesTheUnquotedRating() {
            model.thenRates(call -> answering(call, ratingJson(posting, UNQUOTED), ratingJson(first, FITS)))
                    .thenRates(call -> malformedRating("no tool call"))
                    .thenRates(call -> answering(call, ratingJson(posting, FILLER)));

            Run run = startedAndRun();

            assertThat(storedRating(posting))
                    .extracting(Rating::summary, Rating::minus, Rating::minusQuotes, Rating::missedQuotes)
                    .containsExactly("Asks for German", List.of(GERMAN_MINUS), List.of(), List.of());
            RunAssert.assertThat(run).hasRefused().hasErrors();
        }

        @Test
        void run_costLimitBeforeCorrection_storesTheUnquotedRating() {
            settings.save(AiSettingsFixture.create().withLimits(100, "0.10").build());
            model.thenRates(call -> expensive(answering(call, ratingJson(posting, UNQUOTED), ratingJson(first, FITS))));

            Run run = startedAndRun();

            assertThat(model.ratingCalls()).hasSize(1);
            assertThat(storedRating(posting))
                    .extracting(Rating::summary, Rating::minus, Rating::minusQuotes, Rating::missedQuotes)
                    .containsExactly("Asks for German", List.of(GERMAN_MINUS), List.of(), List.of());
            RunAssert.assertThat(run).hasStopReason(StopReason.LIMIT_COST).hasRefused();
        }

        @Test
        void run_providerFailsOnCorrection_storesTheUnquotedRating() {
            model.thenRates(call -> answering(call, ratingJson(posting, UNQUOTED), ratingJson(first, FITS)))
                    .thenRatingFails(ProviderFailure.KEY_REJECTED);

            Run run = startedAndRun();

            assertThat(storedRating(posting))
                    .extracting(Rating::summary, Rating::minus, Rating::minusQuotes, Rating::missedQuotes)
                    .containsExactly("Asks for German", List.of(GERMAN_MINUS), List.of(), List.of());
            RunAssert.assertThat(run)
                    .hasStopReason(StopReason.KEY_REJECTED)
                    .hasFailedTask(AiTask.RATING, ProviderKind.ANTHROPIC, "Claude Sonnet 5.5");
        }

        @Test
        void run_stoppedWhileCorrectionWaitsToRetry_storesTheUnquotedRating() {
            model.thenRates(call -> answering(call, ratingJson(posting, UNQUOTED), ratingJson(first, FITS)))
                    .thenRatingWaitsToRetry(() -> service.stop(
                            runs.findLatest(RunStage.EVALUATE).orElseThrow().id()));

            Run run = startedAndRun();

            assertThat(storedRating(posting))
                    .extracting(Rating::summary, Rating::minus, Rating::minusQuotes, Rating::missedQuotes)
                    .containsExactly("Asks for German", List.of(GERMAN_MINUS), List.of(), List.of());
            RunAssert.assertThat(run).isOk().hasStopReason(StopReason.STOPPED);
        }

        @Test
        void run_batchPastItsTimeBeforeCorrection_storesTheUnquotedRating() {
            model.thenRates(call -> {
                clock.advance(StageBatches.BATCH_TIME.plusMinutes(1));
                return answering(call, ratingJson(posting, UNQUOTED), ratingJson(first, FITS));
            });

            startedAndRun();

            assertThat(model.ratingCalls()).hasSize(1);
            assertThat(storedRating(posting))
                    .extracting(Rating::summary, Rating::minus, Rating::minusQuotes, Rating::missedQuotes)
                    .containsExactly("Asks for German", List.of(GERMAN_MINUS), List.of(), List.of());
        }

        @Test
        void run_correctionOfOneVacancyTooLarge_storesTheUnquotedRatingAndRefusesNothing() {
            model.thenBriefs(call -> flaggedBrief(TWO_MONTHS_AGO))
                    .thenRates(call -> answering(call, ratingJson(posting, FILLER), ratingJson(first, FITS)))
                    .thenRates(call -> answering(call, ratingJson(posting, UNQUOTED)))
                    .thenRates(call -> answering(call, ratingJson(posting, UNQUOTED_LATER)))
                    .thenRatingFails(ProviderFailure.TOO_LARGE);

            Run run = startedAndRun();

            assertThat(model.ratingCalls()).hasSize(4);
            assertThat(storedRating(posting))
                    .extracting(Rating::summary, Rating::minus, Rating::minusQuotes, Rating::missedQuotes)
                    .containsExactly("Still no quote", List.of(GERMAN_MINUS), List.of(), List.of());
            RunAssert.assertThat(run).isOk().hasRefused();
        }

        @Test
        void run_briefOfUnquotedRatingFindsRedFlag_ratesAgainAndKeepsItWhenNothingBetterComes() {
            model.thenBriefs(call -> flaggedBrief(TWO_MONTHS_AGO))
                    .thenRates(call -> answering(call, ratingJson(posting, UNQUOTED), ratingJson(first, FITS)))
                    .thenRates(call -> malformedRating("no tool call"))
                    .thenRates(call -> malformedRating("no tool call"))
                    .thenRates(call -> malformedRating("no tool call"));

            Run run = startedAndRun();

            assertThat(model.ratingCalls().get(1).corrections()).isEmpty();
            assertThat(storedRating(posting))
                    .extracting(Rating::summary, Rating::minus, Rating::minusQuotes, Rating::missedQuotes)
                    .containsExactly("Asks for German", List.of(GERMAN_MINUS), List.of(), List.of());
            RunAssert.assertThat(run).hasRefused().hasErrors();
        }

        @Test
        void run_briefFailsAfterCorrection_asksOnForTheUnquotedRating() {
            model.thenRates(call -> answering(call, ratingJson(first, UNQUOTED), ratingJson(posting, FILLER)))
                    .thenRates(call -> answering(call, ratingJson(posting, FITS)))
                    .thenBriefFails(ProviderFailure.KEY_REJECTED);

            Run run = startedAndRun();

            assertThat(model.briefCalls()).hasSize(1);
            assertThat(storedRating(first))
                    .extracting(Rating::summary, Rating::minus, Rating::minusQuotes, Rating::missedQuotes)
                    .containsExactly("Fits", List.of(), List.of(), List.of());
            VacancyAssert.assertThat(vacancies.get(posting)).hasStatus(VacancyStatus.NEW);
            RunAssert.assertThat(run).hasStatus(RunStatus.OK).hasStopReason(StopReason.DONE);
        }

        @Test
        void run_providerFailsAfterRedFlagOfAnotherVacancy_storesTheUnquotedRating() {
            model.thenRates(call -> answering(call, ratingJson(first, UNQUOTED), ratingJson(posting, FILLER)))
                    .thenRates(call -> answering(call, ratingJson(posting, FITS)))
                    .thenBriefs(call -> flaggedBrief(TWO_MONTHS_AGO))
                    .thenRatingFails(ProviderFailure.KEY_REJECTED);

            Run run = startedAndRun();

            assertThat(model.ratingCalls()).hasSize(3);
            assertThat(storedRating(first))
                    .extracting(Rating::summary, Rating::minus, Rating::minusQuotes, Rating::missedQuotes)
                    .containsExactly("Asks for German", List.of(GERMAN_MINUS), List.of(), List.of());
            VacancyAssert.assertThat(vacancies.get(posting)).hasStatus(VacancyStatus.PASSED);
            RunAssert.assertThat(run).hasStopReason(StopReason.KEY_REJECTED);
        }

        @Test
        void run_costLimitAfterRedFlagOfAnotherVacancy_storesTheUnquotedRating() {
            settings.save(AiSettingsFixture.create()
                    .withBriefs(true)
                    .withLimits(100, "0.20")
                    .build());
            model.thenRates(call -> answering(call, ratingJson(first, UNQUOTED), ratingJson(posting, FILLER)))
                    .thenRates(call -> answering(call, ratingJson(posting, FITS)))
                    .thenBriefs(call -> flaggedBrief(TWO_MONTHS_AGO))
                    .thenRates(call -> expensive(answering(call, ratingJson(posting, FILLER))));

            Run run = startedAndRun();

            assertThat(model.briefCalls()).hasSize(1);
            assertThat(model.ratingCalls()).hasSize(3);
            assertThat(storedRating(first))
                    .extracting(Rating::summary, Rating::minus, Rating::minusQuotes, Rating::missedQuotes)
                    .containsExactly("Asks for German", List.of(GERMAN_MINUS), List.of(), List.of());
            VacancyAssert.assertThat(vacancies.get(posting)).hasStatus(VacancyStatus.PASSED);
            RunAssert.assertThat(run).hasStopReason(StopReason.LIMIT_COST).hasRefused();
        }

        @Test
        void run_quotedRatingSetAsideForRedFlagOfAnotherVacancy_isStoredInsteadOfTheUnquoted() {
            model.thenRates(call -> answering(call, ratingJson(first, UNQUOTED), ratingJson(posting, FILLER)))
                    .thenRates(call -> answering(call, ratingJson(first, QUOTED), ratingJson(posting, FITS)))
                    .thenBriefs(call -> flaggedBrief(TWO_MONTHS_AGO))
                    .thenRatingFails(ProviderFailure.KEY_REJECTED);

            startedAndRun();

            assertThat(model.ratingCalls()).hasSize(3);
            assertThat(storedRating(first).minusQuotes())
                    .containsExactly(new MinusQuote(GERMAN_MINUS, "German is a plus."));
        }
    }

    @Nested
    @ExtendWith(OutputCaptureExtension.class)
    class UnmarkedNumbers {

        @Test
        void run_findingOfUnmarkedNumber_isSentBackAndTheModelMayMarkIt() {
            model.thenRates(call -> answering(call, ratingJson(posting, UNMARKED), ratingJson(first, FITS)))
                    .thenRates(call -> answering(call, ratingJson(posting, MARKED)));

            startedAndRun();

            assertThat(model.ratingCalls()).hasSize(2);
            assertThat(model.ratingCalls().get(1).corrections())
                    .singleElement()
                    .extracting(ModelCorrection::problem)
                    .asString()
                    .startsWith("Vacancy " + posting.id() + ": minusFound names the numbers [3], which are not in"
                            + " minus.");
            assertThat(storedRating(posting))
                    .extracting(Rating::minus, Rating::minusFound)
                    .containsExactly(List.of(GERMAN_MINUS), List.of(new Finding(GERMAN_MINUS, "German needed")));
        }

        @ParameterizedTest
        @ValueSource(
                strings = {
                    "\"plusFound\": [{\"n\": 2, \"words\": \"Java\"}]",
                    "\"minusFound\": [{\"n\": 3, \"words\": \"German needed\"}]",
                    "\"minusQuotes\": [{\"n\": 3, \"quote\": \"German is a plus.\"}]",
                    "\"plusFound\": [{\"n\": 99, \"words\": \"Java\"}]",
                    "\"minusFound\": [{\"n\": 99, \"words\": \"Agency\"}]",
                    "\"minusQuotes\": [{\"n\": 99, \"quote\": \"German is a plus.\"}]"
                })
        void run_numberStaysUnmarked_storesTheRatingWithoutThatEntry(String entry) {
            String rating = FITS + ", " + entry;
            model.thenRates(call -> answering(call, ratingJson(posting, rating), ratingJson(first, FITS)))
                    .thenRates(call -> answering(call, ratingJson(posting, rating)))
                    .thenRates(call -> answering(call, ratingJson(posting, rating)));

            Run run = startedAndRun();

            assertThat(model.ratingCalls()).hasSize(3);
            assertThat(storedRating(posting))
                    .extracting(
                            Rating::summary,
                            Rating::score,
                            Rating::plus,
                            Rating::minus,
                            Rating::plusFound,
                            Rating::minusFound,
                            Rating::minusQuotes)
                    .containsExactly(
                            "Staff role that fits", PLUS_ONE, List.of(1), List.of(), List.of(), List.of(), List.of());
            RunAssert.assertThat(run).hasRefused().hasErrors();
        }

        @Test
        void run_severalEntriesStayUnmarked_keepsTheOtherFindingsAndQuotesAndLogsTheNumbers(CapturedOutput output) {
            model.thenRates(call -> answering(call, ratingJson(posting, SEVERAL_UNMARKED), ratingJson(first, FITS)))
                    .thenRates(call -> answering(call, ratingJson(posting, SEVERAL_UNMARKED)))
                    .thenRates(call -> answering(call, ratingJson(posting, SEVERAL_UNMARKED)));

            startedAndRun();

            assertThat(storedRating(posting))
                    .extracting(Rating::plus, Rating::minus, Rating::plusFound, Rating::minusFound, Rating::minusQuotes)
                    .containsExactly(
                            List.of(1),
                            List.of(GERMAN_MINUS),
                            List.of(new Finding(1, "Staff scope")),
                            List.of(new Finding(GERMAN_MINUS, "German needed")),
                            List.of(new MinusQuote(GERMAN_MINUS, "German is a plus.")));
            assertThat(output.getOut().lines())
                    .filteredOn(line -> line.contains("no correction left"))
                    .singleElement()
                    .asString()
                    .endsWith("Vacancy " + posting.id() + ": no correction left, the rating is taken without the"
                            + " entries of numbers it does not mark: plusFound [2], minusFound [99], minusQuotes [4]");
        }

        @Test
        void run_emptySummaryBesideAnUnmarkedNumber_namesBothAndRatesTheCorrection() {
            model.thenRates(call ->
                            answering(call, ratingJson(posting, EMPTY_SUMMARY_AND_UNMARKED), ratingJson(first, FITS)))
                    .thenRates(call -> answering(call, ratingJson(posting, MARKED)));

            startedAndRun();

            assertThat(model.ratingCalls()).hasSize(2);
            assertThat(model.ratingCalls().get(1).corrections())
                    .singleElement()
                    .extracting(ModelCorrection::problem)
                    .isEqualTo(emptySummaryAndUnmarked(posting));
            assertThat(storedSummary(posting)).isEqualTo("Asks for German");
        }

        @Test
        void run_summaryGivenAfterAnEmptyOneButNumberStaysUnmarked_storesTheRatingWithoutThatEntry() {
            model.thenRates(call ->
                            answering(call, ratingJson(posting, EMPTY_SUMMARY_AND_UNMARKED), ratingJson(first, FITS)))
                    .thenRates(call -> answering(call, ratingJson(posting, UNMARKED)))
                    .thenRates(call -> answering(call, ratingJson(posting, UNMARKED)));

            startedAndRun();

            assertThat(model.ratingCalls()).hasSize(3);
            assertThat(storedRating(posting))
                    .extracting(Rating::summary, Rating::score, Rating::minus, Rating::minusFound)
                    .containsExactly("Staff role that fits", PLUS_ONE, List.of(), List.of());
        }

        @Test
        void run_anotherFaultBesideAnUnmarkedNumber_refusesThatVacancyAndRatesTheOther() {
            model.thenRates(call ->
                            answering(call, ratingJson(posting, FILLER_AND_UNMARKED), ratingJson(first, UNMARKED)))
                    .thenRates(call ->
                            answering(call, ratingJson(posting, FILLER_AND_UNMARKED), ratingJson(first, UNMARKED)))
                    .thenRates(call ->
                            answering(call, ratingJson(posting, FILLER_AND_UNMARKED), ratingJson(first, UNMARKED)));

            startedAndRun();

            assertThat(vacancies.get(posting).evaluation().findRating()).isEmpty();
            assertThat(storedSummary(first)).isEqualTo("Staff role that fits");
        }

        @Test
        void run_unknownNumberInPlusBesideAnUnmarkedNumber_leavesItWaiting() {
            model.thenRates(call -> answering(call, ratingJson(posting, UNKNOWN_AND_UNMARKED), ratingJson(first, FITS)))
                    .thenRates(call -> answering(call, ratingJson(posting, UNKNOWN_AND_UNMARKED)))
                    .thenRates(call -> answering(call, ratingJson(posting, UNKNOWN_AND_UNMARKED)));

            Run run = startedAndRun();

            VacancyAssert.assertThat(vacancies.get(posting)).hasStatus(VacancyStatus.PASSED);
            assertThat(vacancies.get(posting).evaluation().findRating()).isEmpty();
            assertThat(storedSummary(first)).isEqualTo("Staff role that fits");
            RunAssert.assertThat(run).hasErrors("Vacancy " + posting.id() + ": Unknown plus numbers: [99]");
        }

        @Test
        void run_costLimitWhileCorrectionsAreLeft_leavesItWaiting() {
            settings.save(AiSettingsFixture.create().withLimits(100, "0.10").build());
            model.thenRates(call -> expensive(answering(call, ratingJson(posting, UNMARKED), ratingJson(first, FITS))));

            Run run = startedAndRun();

            assertThat(vacancies.get(posting).evaluation().findRating()).isEmpty();
            RunAssert.assertThat(run).hasStopReason(StopReason.LIMIT_COST);
        }
    }

    @Nested
    class FillerSummaries {

        @Test
        void run_fillerOnCorrectionCall_asksAgainForThatVacancyAlone() {
            model.thenRates(call -> answering(call, ratingJson(first, FITS)))
                    .thenRates(call -> answering(call, ratingJson(posting, FILLER)))
                    .thenRates(call -> answering(call, ratingJson(posting, FITS)));

            startedAndRun();

            assertThat(model.ratingCalls()).hasSize(3);
            assertThat(model.ratingCalls().get(2).corrections())
                    .last()
                    .extracting(ModelCorrection::problem, ModelCorrection::only)
                    .containsExactly(fillerSummary(posting), "the vacancies [" + posting.id() + "]");
            assertThat(storedSummary(posting)).isEqualTo("Staff role that fits");
            assertThat(storedSummary(first)).isEqualTo("Staff role that fits");
        }

        @Test
        void run_fillerEveryTime_leavesItWaitingAndKeepsTheOthers() {
            model.thenRates(call -> answering(call, ratingJson(posting, FILLER), ratingJson(first, FITS)))
                    .thenRates(call -> answering(call, ratingJson(posting, FILLER)))
                    .thenRates(call -> answering(call, ratingJson(posting, FILLER)));

            Run run = startedAndRun();

            assertThat(model.ratingCalls()).hasSize(3);
            VacancyAssert.assertThat(vacancies.get(posting)).hasStatus(VacancyStatus.PASSED);
            assertThat(vacancies.get(posting).evaluation().findRating()).isEmpty();
            assertThat(storedSummary(first)).isEqualTo("Staff role that fits");
            RunAssert.assertThat(run)
                    .hasRefused(new RefusedVacancy(
                            posting.id(),
                            RunStage.RATING,
                            Journey.CRITERIA.version(),
                            fillerSummary(posting),
                            posting.role(),
                            posting.company()));
        }

        @Test
        void run_fillerForVacancyNotAsked_reachesNoVacancy() {
            model.thenRates(call -> answering(call, ratingJson(first, FITS)))
                    .thenRates(call -> answering(
                            call,
                            ratingJson(posting, FITS),
                            ratingJson(first, FILLER),
                            ratingJson("vacancy-elsewhere", FILLER)));

            Run run = startedAndRun();

            assertThat(model.ratingCalls()).hasSize(2);
            assertThat(storedSummary(first)).isEqualTo("Staff role that fits");
            assertThat(storedSummary(posting)).isEqualTo("Staff role that fits");
            RunAssert.assertThat(run).hasRefused();
        }
    }

    @Nested
    class RejectionsInWords {

        @Test
        void run_rejectionOnlyInSummary_asksAgainAndFiltersWithRuleAndQuote() {
            model.thenRates(call ->
                            answering(call, withoutVerdict(posting, REJECTED_IN_WORDS), ratingJson(first, FITS)))
                    .thenRates(call -> answering(call, rejectionJson(posting)));

            Run run = startedAndRun();

            assertThat(model.ratingCalls()).hasSize(2);
            assertThat(model.ratingCalls().get(1).corrections())
                    .singleElement()
                    .extracting(ModelCorrection::problem, ModelCorrection::only)
                    .containsExactly(verdictMissing(posting), "the vacancies [" + posting.id() + "]");
            VacancyAssert.assertThat(vacancies.get(posting))
                    .hasStatus(VacancyStatus.FILTERED)
                    .evaluation()
                    .hasNoRating()
                    .hasFilter(FilterResultFixture.rejectedAtRating("level", "German is a plus."));
            assertThat(storedSummary(first)).isEqualTo("Staff role that fits");
            RunAssert.assertThat(run)
                    .hasRefused()
                    .hasErrors()
                    .hasStepCounters(new BuiltInCounters(2, 0, 0, 1, 1, 0, 0, 1, 0, 2));
        }

        @Test
        void run_rejectionOnlyInSummaryEveryTime_leavesItWaitingAndKeepsTheOthers() {
            model.thenRates(call ->
                            answering(call, withoutVerdict(posting, REJECTED_IN_WORDS), ratingJson(first, FITS)))
                    .thenRates(call -> answering(call, withoutVerdict(posting, REJECTED_IN_WORDS)))
                    .thenRates(call -> answering(call, withoutVerdict(posting, REJECTED_IN_WORDS)));

            Run run = startedAndRun();

            assertThat(model.ratingCalls()).hasSize(3);
            VacancyAssert.assertThat(vacancies.get(posting))
                    .hasStatus(VacancyStatus.PASSED)
                    .evaluation()
                    .hasNoRating();
            assertThat(storedSummary(first)).isEqualTo("Staff role that fits");
            assertThat(modelCalls.calls())
                    .filteredOn(call -> call.stage() == EvaluationStage.RATING)
                    .hasSize(3)
                    .extracting(call -> call.outcome().errors())
                    .containsOnly(
                            List.of(new CallError(posting.id(), CallErrorKind.PART_SHAPE, verdictMissing(posting))));
            RunAssert.assertThat(run)
                    .hasRefused(new RefusedVacancy(
                            posting.id(),
                            RunStage.RATING,
                            Journey.CRITERIA.version(),
                            verdictMissing(posting),
                            posting.role(),
                            posting.company()));
        }

        @Test
        void run_ratingWithNothingMarked_isStoredAtOnce() {
            model.thenRates(call -> answering(call, ratingJson(posting, NOTHING_APPLIES), ratingJson(first, FITS)));

            startedAndRun();

            assertThat(model.ratingCalls()).hasSize(1);
            VacancyAssert.assertThat(vacancies.get(posting)).hasStatus(VacancyStatus.NEW);
            assertThat(storedRating(posting))
                    .extracting(Rating::summary, Rating::plus, Rating::minus)
                    .containsExactly("Nothing applies", List.of(), List.of());
        }
    }

    @Nested
    class Rates {

        @Test
        void run_findingsWithoutNumbers_asksAgainForThatVacancyAndScoresTheCorrection() {
            model.thenRates(call -> answering(
                            call, ratingJson(posting, FOUND_WITHOUT_NUMBERS), ratingJson(first, NOTHING_APPLIES)))
                    .thenRates(call -> answering(call, ratingJson(posting, FOUND_WITH_NUMBERS)));

            Run run = startedAndRun();

            assertThat(model.ratingCalls().get(1).corrections())
                    .containsExactly(new ModelCorrection(
                            model.ratingCalls().get(1).corrections().getFirst().answer(),
                            numbersMissing(posting),
                            "the vacancies [" + posting.id() + "]"));
            VacancyAssert.assertThat(vacancies.get(posting))
                    .hasStatus(VacancyStatus.NEW)
                    .evaluation()
                    .hasScore(PLUS_ONE);
            assertThat(vacancies.get(posting).evaluation().findRating())
                    .get()
                    .extracting(Rating::group, Rating::plus, Rating::plusFound)
                    .containsExactly(PLUS_ONE.band().key(), List.of(1), List.of(new Finding(1, "Staff scope")));
            VacancyAssert.assertThat(vacancies.get(first)).hasStatus(VacancyStatus.NEW);
            RunAssert.assertThat(run).hasRefused().hasErrors();
        }

        @Test
        void run_findingsWithoutNumbersEveryTime_leavesItWaitingWithoutRating() {
            model.thenRates(call -> answering(
                            call, ratingJson(posting, FOUND_WITHOUT_NUMBERS), ratingJson(first, NOTHING_APPLIES)))
                    .thenRates(call -> answering(call, ratingJson(posting, FOUND_WITHOUT_NUMBERS)))
                    .thenRates(call -> answering(call, ratingJson(posting, FOUND_WITHOUT_NUMBERS)));

            Run run = startedAndRun();

            assertThat(model.ratingCalls()).hasSize(3);
            VacancyAssert.assertThat(vacancies.get(posting)).hasStatus(VacancyStatus.PASSED);
            assertThat(vacancies.get(posting).evaluation().findRating()).isEmpty();
            assertThat(service.status().skipped()).isEqualTo(1);
            RunAssert.assertThat(run)
                    .hasRefused(new RefusedVacancy(
                            posting.id(),
                            RunStage.RATING,
                            Journey.CRITERIA.version(),
                            numbersMissing(posting),
                            posting.role(),
                            posting.company()));
        }

        @Test
        void run_passedVacancy_isNewWithScore() {
            Run run = startedAndRun();

            VacancyAssert.assertThat(vacancies.get(posting))
                    .hasStatus(VacancyStatus.NEW)
                    .evaluation()
                    .hasScore(PLUS_ONE);
            RunAssert.assertThat(run)
                    .isOk()
                    .hasStopReason(StopReason.DONE)
                    .hasStepCounters(new BuiltInCounters(2, 0, 0, 2, 0, 1, 0, 2, 0, 2));
        }

        @Test
        void run_ratingCall_carriesGuideLargeModelAndCompany() {
            startedAndRun();

            RatingCall call = model.ratingCalls().getFirst();
            assertThat(call.guide()).isEqualTo(new EvaluationGuides().guide(EvaluationStage.RATING));
            assertThat(call.target().model()).isEqualTo(ModelTableFixture.SONNET);
            assertThat(call.batch().criteria()).isEqualTo(Journey.CRITERIA);
            assertThat(call.batch().companies()).extracting(Company::name).containsExactly(COMPANY);
            assertThat(call.today()).isEqualTo(LocalDate.of(2026, 12, 5));
        }

        @Test
        void run_serverRefusesRating_handsRefusalBackAndStoresSecond() {
            model.thenRates(BuiltInEvaluationServiceRatingTest::rejectingFirstWithQuoteNotInText);

            startedAndRun();

            assertThat(model.ratingCalls()).hasSize(2);
            assertThat(model.ratingCalls().get(1).corrections())
                    .extracting(ModelCorrection::problem)
                    .singleElement()
                    .asString()
                    .startsWith("Vacancy ");
            VacancyAssert.assertThat(vacancies.get(posting)).hasStatus(VacancyStatus.NEW);
        }

        @Test
        void run_blankReject_ratesWithoutCorrectionOrRefusal() {
            model.thenRates(call -> judging("rate", "{\"criterion\": \"\", \"quote\": \"\"}", call));

            Run run = startedAndRun();

            assertThat(model.ratingCalls()).hasSize(1);
            VacancyAssert.assertThat(vacancies.get(posting))
                    .hasStatus(VacancyStatus.NEW)
                    .evaluation()
                    .hasScore(PLUS_ONE);
            RunAssert.assertThat(run).isOk().hasStopReason(StopReason.DONE).hasRefused();
        }

        @Test
        void run_rejectAlwaysWithoutCriterion_neitherRatesNorRejects() {
            String reject = "{\"criterion\": \"\", \"quote\": \"Junior role\"}";
            model.thenRates(call -> judging("reject", reject, call))
                    .thenRates(call -> judging("reject", reject, call))
                    .thenRates(call -> judging("reject", reject, call));

            startedAndRun();

            assertThat(model.ratingCalls().get(1).corrections())
                    .extracting(ModelCorrection::problem)
                    .singleElement()
                    .asString()
                    .contains("The field reject.criterion is blank. To reject the vacancy, send verdict \"reject\"");
            VacancyAssert.assertThat(vacancies.get(posting)).hasStatus(VacancyStatus.PASSED);
            assertThat(service.status().skipped()).isEqualTo(2);
        }

        @Test
        void run_malformedRating_handsProblemBack() {
            model.thenRates(call -> malformedRating("no tool call"));

            startedAndRun();

            assertThat(model.ratingCalls().get(1).corrections())
                    .containsExactly(new ModelCorrection("a text without the tool call", "no tool call"));
        }

        @Test
        void run_oneRatingAlwaysWithoutSummary_ratesOthersAndRefusesOnlyIt() {
            Vacancy other = store(
                    vacancies,
                    journeys.discovered("Senior Java Engineer", COMPANY_ID, COMPANY, NOW)
                            .fetched());
            model.thenRates(call -> summaryMissingFor(posting, call))
                    .thenRates(call -> summaryMissingFor(posting, call))
                    .thenRates(call -> summaryMissingFor(posting, call));

            Run run = startedAndRun();

            VacancyAssert.assertThat(vacancies.get(other)).hasStatus(VacancyStatus.NEW);
            VacancyAssert.assertThat(vacancies.get(posting)).hasStatus(VacancyStatus.PASSED);
            RunAssert.assertThat(run)
                    .hasRefused(new RefusedVacancy(
                            posting.id(),
                            RunStage.RATING,
                            Journey.CRITERIA.version(),
                            summaryMissing(posting),
                            posting.role(),
                            posting.company()))
                    .hasErrors(summaryMissing(posting));
        }

        @Test
        void run_correctionReturnsOnlyTheCorrectedVacancy_ratesAll() {
            Vacancy other = store(
                    vacancies,
                    journeys.discovered("Senior Java Engineer", COMPANY_ID, COMPANY, NOW)
                            .fetched());
            model.thenRates(call -> summaryMissingFor(posting, call)).thenRates(call -> ratingOnly(posting, call));

            Run run = startedAndRun();

            assertThat(model.ratingCalls()).hasSize(2);
            assertThat(model.ratingCalls().get(1).corrections())
                    .extracting(ModelCorrection::only)
                    .containsExactly("the vacancies [" + posting.id() + "]");
            VacancyAssert.assertThat(vacancies.get(posting)).hasStatus(VacancyStatus.NEW);
            VacancyAssert.assertThat(vacancies.get(other)).hasStatus(VacancyStatus.NEW);
            RunAssert.assertThat(run).hasRefused().hasErrors();
        }

        @Test
        void run_correctionsFailAgain_keepsRatingsOfFirstAnswer() {
            Vacancy other = store(
                    vacancies,
                    journeys.discovered("Senior Java Engineer", COMPANY_ID, COMPANY, NOW)
                            .fetched());
            model.thenRates(call -> summaryMissingFor(posting, call))
                    .thenRates(call -> malformedRating("no tool call"))
                    .thenRates(call -> rated(List.of()));

            Run run = startedAndRun();

            VacancyAssert.assertThat(vacancies.get(other)).hasStatus(VacancyStatus.NEW);
            RunAssert.assertThat(run).hasErrors("Vacancy " + posting.id() + ": the answer gave nothing for it");
        }

        @Test
        void run_companyRatedInTwoAnswers_getsOneBrief() {
            store(
                    vacancies,
                    journeys.discovered("Senior Java Engineer", COMPANY_ID, COMPANY, NOW)
                            .fetched());
            model.thenRates(call -> summaryMissingFor(posting, call));

            startedAndRun();

            assertThat(model.briefCalls()).hasSize(1);
        }

        @Test
        void run_longFindingAndUnknownMark_ratesWithoutCorrection() {
            model.thenRates(call -> ReadRatings.read(
                    call,
                    call.batch().vacancies().stream()
                            .map(vacancy -> "{\"vacancyId\": \"" + vacancy.id()
                                    + "\", \"verdict\": \"rate\", \"plus\": [1], \"minus\": [], \"summary\": \"Fits\", \"marks\": [\"level\"],"
                                    + " \"plusFound\": [{\"n\": 1, \"words\": \"OT engineering, not Java\"}]}")
                            .collect(Collectors.joining(", ", "{\"ratings\": [", "]}"))));

            Run run = startedAndRun();

            assertThat(model.ratingCalls()).hasSize(1);
            VacancyAssert.assertThat(vacancies.get(posting))
                    .hasStatus(VacancyStatus.NEW)
                    .evaluation()
                    .hasScore(PLUS_ONE);
            assertThat(vacancies
                            .get(posting)
                            .evaluation()
                            .findRating()
                            .orElseThrow()
                            .plusFound())
                    .containsExactly(new Finding(1, "OT engineering, not Java"));
            RunAssert.assertThat(run).hasRefused().hasErrors();
        }

        @Test
        void run_oneRatingWithoutSummary_correctionNamesOnlyIt() {
            store(
                    vacancies,
                    journeys.discovered("Senior Java Engineer", COMPANY_ID, COMPANY, NOW)
                            .fetched());
            model.thenRates(call -> summaryMissingFor(posting, call));

            startedAndRun();

            assertThat(model.ratingCalls().get(1).corrections())
                    .extracting(ModelCorrection::problem)
                    .containsExactly(summaryMissing(posting));
        }

        @Test
        void run_alwaysMalformed_refusesVacancyWithoutLeaseExpired() {
            model.thenRates(call -> malformedRating("no tool call"))
                    .thenRates(call -> malformedRating("no tool call"))
                    .thenRates(call -> malformedRating("no tool call"));

            Run run = startedAndRun();

            RunAssert.assertThat(run).hasStatus(RunStatus.OK).hasStopReason(StopReason.DONE);
            VacancyAssert.assertThat(vacancies.get(posting)).hasStatus(VacancyStatus.PASSED);
            assertThat(vacancies.get(posting).lease()).isNull();
        }

        @Test
        void run_stoppedWhileRatingWaitsToRetry_releasesBatchAndEndsStopped() {
            model.thenRatingWaitsToRetry(() -> service.stop(
                    runs.findLatest(RunStage.EVALUATE).orElseThrow().id()));

            Run run = startedAndRun();

            RunAssert.assertThat(run).isOk().hasStopReason(StopReason.STOPPED);
            VacancyAssert.assertThat(vacancies.get(posting)).hasStatus(VacancyStatus.PASSED);
            assertThat(vacancies.get(posting).lease()).isNull();
        }

        @Test
        void run_ratingBatchPastItsTime_releasesItAndRatesItAgain() {
            model.thenRates(call -> {
                clock.advance(StageBatches.BATCH_TIME.plusMinutes(1));
                return malformedRating("no tool call");
            });

            Run run = startedAndRun();

            assertThat(model.ratingCalls()).hasSize(2);
            assertThat(model.ratingCalls().get(1).corrections()).isEmpty();
            RunAssert.assertThat(run).isOk().hasStopReason(StopReason.DONE).hasRefused();
            VacancyAssert.assertThat(vacancies.get(posting)).hasStatus(VacancyStatus.NEW);
        }

        @Test
        void status_refusedRatingRatedByAgent_isSkippedNoMore() {
            model.thenRates(call -> malformedRating("no tool call"))
                    .thenRates(call -> malformedRating("no tool call"))
                    .thenRates(call -> malformedRating("no tool call"));
            startedAndRun();
            int skippedBefore = service.status().skipped();
            Batch batch = agent().nextBatch(EvaluationStage.RATING, 10, null).orElseThrow();

            agent().submitRating(batch.id(), fitting(batch));

            assertThat(skippedBefore).isEqualTo(2);
            assertThat(service.status().skipped()).isZero();
        }

        @Test
        void run_keyRejected_releasesBatchAndEndsKeyRejected() {
            model.thenRatingFails(ProviderFailure.KEY_REJECTED);

            Run run = startedAndRun();

            RunAssert.assertThat(run).hasStatus(RunStatus.FAILED).hasStopReason(StopReason.KEY_REJECTED);
            assertThat(vacancies.get(posting).lease()).isNull();
        }
    }

    @Nested
    class ForcedToolChoice {

        @Test
        void run_economy_leavesHaikuToThinkAtTheRating() {
            settings.save(AiSettingsFixture.create().withTier(ModelTier.ECONOMY).build());

            startedAndRun();

            assertThat(model.ratingCalls()).isNotEmpty().allSatisfy(call -> {
                assertThat(call.target().model()).isEqualTo(ModelTableFixture.HAIKU);
                assertThat(call.target().thinksOnlyToRate()).isTrue();
            });
        }

        @ParameterizedTest
        @EnumSource(names = {"BALANCED", "QUALITY"})
        void run_otherTiers_rateAsTheyAnswerEveryOtherCall(ModelTier tier) {
            settings.save(AiSettingsFixture.create().withTier(tier).build());

            startedAndRun();

            assertThat(model.ratingCalls()).isNotEmpty().allSatisfy(call -> {
                assertThat(call.target().forcedToolChoice()).isFalse();
                assertThat(call.target().ratingForcedToolChoice()).isFalse();
            });
        }

        @Test
        void run_unknownModelChosenByHand_isMadeToCallToolAtTheRating() {
            settings.save(AiSettingsFixture.create()
                    .withModels(ModelTableFixture.HAIKU, "claude-haiku-9")
                    .withLimits(100, "0")
                    .build());
            catalog.offers(List.of(
                    HAIKU,
                    OfferedModelFixture.of("claude-haiku-9", "Claude Haiku 9", "haiku")
                            .build()));

            startedAndRun();

            assertThat(model.ratingCalls())
                    .isNotEmpty()
                    .allSatisfy(call ->
                            assertThat(call.target().ratingForcedToolChoice()).isTrue());
        }
    }

    @Nested
    class Briefs {

        @Test
        void run_companyWithoutBrief_savesBriefBeforeRating() {
            startedAndRun();

            assertThat(storedCompany().brief().shortBrief())
                    .isEqualTo(new Company.Brief("About " + COMPANY + ": not found", LocalDate.of(2026, 12, 5)));
        }

        @Test
        void run_briefCall_carriesCompanyAloneWithSearchingLargeModel() {
            startedAndRun();

            assertThat(model.briefCalls()).singleElement().satisfies(call -> {
                assertThat(call.company()).isEqualTo(COMPANY);
                assertThat(call.aliases()).containsExactly("Example Post");
                assertThat(call.guide()).isEqualTo(new EvaluationGuides().part(GuidePart.BRIEF));
                assertThat(call.target().model()).isEqualTo(ModelTableFixture.SONNET);
            });
        }

        @Test
        void run_briefCall_carriesNeitherCriteriaNorTextsOfVacancies() {
            startedAndRun();

            BriefCall call = model.briefCalls().getFirst();
            assertThat(call.toString())
                    .doesNotContain(VacancyFixture.TEXT)
                    .doesNotContain(posting.role())
                    .doesNotContain("Java, Spring, Kafka")
                    .doesNotContain("Company red flags in the last 12 months")
                    .doesNotContain("Junior, Mid");
        }

        @Test
        void run_redBand_writesNoBrief() {
            model.thenRates(BuiltInEvaluationServiceRatingTest::allRed);

            startedAndRun();

            assertThat(model.briefCalls()).isEmpty();
        }

        @Test
        void run_freshBrief_writesNoBrief() {
            companies.update(CompanyFixture.create()
                    .withId(COMPANY_ID)
                    .withBrief(new Company.Briefs(new Company.Brief("Known", LocalDate.of(2026, 11, 1)), null))
                    .build());

            startedAndRun();

            assertThat(model.briefCalls()).isEmpty();
        }

        @Test
        void run_briefsTurnedOff_writesNoneAndSkipsNone() {
            settings.save(AiSettingsFixture.create().withBriefs(false).build());

            Run run = startedAndRun();

            assertThat(model.briefCalls()).isEmpty();
            RunAssert.assertThat(run).hasStepCounters(new BuiltInCounters(2, 0, 0, 2, 0, 0, 0, 2, 0, 2));
        }

        @Test
        void run_providerWithoutWebSearch_ratesAndCountsBriefSkipped() {
            model.withoutWebSearch();

            Run run = startedAndRun();

            assertThat(model.briefCalls()).isEmpty();
            RunAssert.assertThat(run)
                    .hasStatus(RunStatus.OK)
                    .hasStepCounters(new BuiltInCounters(2, 0, 0, 2, 0, 0, 1, 2, 0, 2));
            assertThat(run.errors())
                    .containsExactly("Task company briefs is off for the rest of the run:"
                            + " Model claude-sonnet-5-5 of Anthropic has no web search");
            VacancyAssert.assertThat(vacancies.get(posting)).hasStatus(VacancyStatus.NEW);
        }

        @Test
        void run_modelWritesNoBrief_ratesAndCountsSkipped() {
            model.thenBriefs(call -> noBrief("You ended your turn (end_turn) without calling the tool save_brief"));

            Run run = startedAndRun();

            RunAssert.assertThat(run)
                    .hasStatus(RunStatus.OK)
                    .hasStepCounters(new BuiltInCounters(2, 0, 0, 2, 0, 0, 1, 2, 0, 2));
            assertThat(run.errors()).singleElement().asString().startsWith("No brief of " + COMPANY);
        }

        @Test
        void run_briefRefused_sendsItBackAndSavesTheCorrectedOne() {
            model.thenBriefs(call -> refusedBrief("{\"text\":\"Pakete.\"}", "The brief is not in English"));

            Run run = startedAndRun();

            assertThat(model.briefCalls())
                    .extracting(BriefCall::corrections)
                    .containsExactly(
                            List.of(),
                            List.of(new ModelCorrection("{\"text\":\"Pakete.\"}", "The brief is not in English")));
            assertThat(storedCompany().brief().shortBrief())
                    .isEqualTo(new Company.Brief("About " + COMPANY + ": not found", LocalDate.of(2026, 12, 5)));
            RunAssert.assertThat(run).isOk().hasErrors();
        }

        @Test
        void run_refusedBriefSearchedAndCorrectionDidNot_savesThePagesOfTheSearch() {
            Company.WebPage news = new Company.WebPage("https://example.com/news", "News");
            model.thenBriefs(call -> refusedBriefAfterSearch("{}", "The brief is not in English", news));

            startedAndRun();

            assertThat(storedCompany().brief().shortBrief().sources()).containsExactly(news);
        }

        @Test
        void run_briefRefusedAfterEveryCorrection_storesNoneAndSaysSo() {
            model.thenBriefs(call -> refusedBrief("{}", "first"))
                    .thenBriefs(call -> refusedBrief("{}", "second"))
                    .thenBriefs(call -> refusedBrief("{}", "The brief is not in English"));

            Run run = startedAndRun();

            assertThat(model.briefCalls()).hasSize(3);
            assertThat(storedCompany().brief().shortBrief()).isNull();
            RunAssert.assertThat(run)
                    .hasStatus(RunStatus.OK)
                    .hasStepCounters(new BuiltInCounters(2, 0, 0, 2, 0, 0, 1, 2, 0, 2))
                    .hasErrors("No brief of " + COMPANY + ": The brief is not in English");
        }

        @Test
        void run_providerRefusesBrief_turnsBriefsOffForRun() {
            companies.insert(
                    CompanyFixture.create().unsaved().withName("Example Two AG").build());
            store(
                    vacancies,
                    journeys.discovered("Senior Java Engineer", "c2", "Example Two AG", NOW)
                            .fetched());
            model.thenBriefFails(ProviderFailure.REJECTED_REQUEST);

            Run run = startedAndRun();

            assertThat(model.briefCalls()).hasSize(1);
            RunAssert.assertThat(run)
                    .hasStatus(RunStatus.OK)
                    .hasStopReason(StopReason.DONE)
                    .hasStepCounters(new BuiltInCounters(3, 0, 0, 3, 0, 0, 2, 3, 0, 3));
            assertThat(run.errors())
                    .containsExactly("Task company briefs is off for the rest of the run:"
                            + " Anthropic answered with REJECTED_REQUEST");
        }
    }

    @Nested
    class NoWebSearchOfKey {

        @Test
        void run_keyWithoutWebSearch_blocksOnlyTheBriefsAndRates() {
            model.thenBriefFails(ProviderFailure.WEB_SEARCH_UNAVAILABLE);

            Run run = startedAndRun();

            assertThat(model.briefCalls()).hasSize(1);
            RunAssert.assertThat(run)
                    .hasStatus(RunStatus.OK)
                    .hasStopReason(StopReason.DONE)
                    .hasBlockedTask(AiTask.COMPANY_BRIEFS, TaskProblem.WEB_SEARCH_UNAVAILABLE);
            VacancyAssert.assertThat(vacancies.get(posting)).hasStatus(VacancyStatus.NEW);
        }
    }

    @Nested
    class RedFlags {

        @Test
        void run_briefFindsRecentRedFlag_ratesAgainWithIt() {
            model.thenBriefs(call -> flaggedBrief(TWO_MONTHS_AGO));

            startedAndRun();

            assertThat(model.ratingCalls()).hasSize(2);
            RatingCall again = model.ratingCalls().get(1);
            assertThat(again.corrections()).isEmpty();
            assertThat(again.batch().companies())
                    .singleElement()
                    .extracting(Company::redFlags)
                    .asInstanceOf(InstanceOfAssertFactories.LIST)
                    .hasSize(1);
        }

        @Test
        void run_secondRatingAfterRedFlagNeverUsable_keepsFirstRatings() {
            model.thenBriefs(call -> flaggedBrief(TWO_MONTHS_AGO))
                    .thenRates(FakeEvaluationModel::ratingAll)
                    .thenRates(call -> malformedRating("no tool call"))
                    .thenRates(call -> malformedRating("no tool call"))
                    .thenRates(call -> malformedRating("no tool call"));

            Run run = startedAndRun();

            assertThat(model.ratingCalls()).hasSize(4);
            VacancyAssert.assertThat(vacancies.get(posting)).hasStatus(VacancyStatus.NEW);
            RunAssert.assertThat(run).hasRefused().hasErrors();
        }

        @Test
        void run_secondRatingAfterRedFlagWithEmptySummary_namesEveryFaultAndRatesTheCorrection() {
            model.thenBriefs(call -> flaggedBrief(TWO_MONTHS_AGO))
                    .thenRates(FakeEvaluationModel::ratingAll)
                    .thenRates(call ->
                            answering(call, ratingJson(posting, EMPTY_SUMMARY_AND_UNMARKED), ratingJson(first, FITS)))
                    .thenRates(call -> answering(call, ratingJson(posting, MARKED)));

            Run run = startedAndRun();

            assertThat(model.ratingCalls()).hasSize(3);
            assertThat(model.ratingCalls().get(2).corrections())
                    .singleElement()
                    .extracting(ModelCorrection::problem)
                    .isEqualTo(emptySummaryAndUnmarked(posting));
            assertThat(storedRating(posting))
                    .extracting(Rating::summary, Rating::minus)
                    .containsExactly("Asks for German", List.of(GERMAN_MINUS));
            VacancyAssert.assertThat(vacancies.get(posting)).hasStatus(VacancyStatus.NEW);
            RunAssert.assertThat(run).hasErrors();
        }

        @Test
        void run_briefFindsOldRedFlag_ratesOnce() {
            model.thenBriefs(call -> flaggedBrief(TWO_YEARS_AGO));

            startedAndRun();

            assertThat(model.ratingCalls()).hasSize(1);
        }

        @Test
        void run_companyHadRecentRedFlag_ratesOnce() {
            companies.update(CompanyFixture.create()
                    .withId(COMPANY_ID)
                    .withRedFlags(new Company.RedFlag("Layoffs", "https://example.com/old", TWO_MONTHS_AGO))
                    .build());
            model.thenBriefs(call -> flaggedBrief(TWO_MONTHS_AGO));

            startedAndRun();

            assertThat(model.ratingCalls()).hasSize(1);
        }
    }

    @Nested
    class Usage {

        @Test
        void run_briefCall_addsItsUsageToLargeModel() {
            Run run = startedAndRun();

            assertThat(run.builtIn().orElseThrow().usage())
                    .extracting(ModelUsage::model, ModelUsage::tokens)
                    .containsExactly(
                            tuple(
                                    anthropic(ModelTableFixture.HAIKU),
                                    FakeEvaluationModel.USAGE
                                            .plus(FakeEvaluationModel.USAGE)
                                            .plus(FakeEvaluationModel.USAGE)),
                            tuple(
                                    anthropic(ModelTableFixture.SONNET),
                                    FakeEvaluationModel.USAGE.plus(FakeEvaluationModel.USAGE)));
        }
    }

    @Nested
    class NothingSaved {

        private static final TokenUsage THREE_DOLLARS_ON_SONNET = new TokenUsage(1_500_000, 0, 0, 0, 0);

        private void fetchedOfPostingsCompany(int count) {
            IntStream.range(0, count)
                    .forEach(i -> store(
                            vacancies,
                            journeys.discovered("Senior Software Engineer", COMPANY_ID, COMPANY, NOW)
                                    .fetched()));
        }

        private int ratedVacancies() {
            return model.ratingCalls().stream()
                    .mapToInt(call -> call.batch().vacancies().size())
                    .sum();
        }

        @Test
        void run_costlyRatings_ratesAHundredAndWritesTheBrief() {
            fetchedOfPostingsCompany(98);
            model.thenRates(call -> costing(FakeEvaluationModel.ratingAll(call), THREE_DOLLARS_ON_SONNET));

            Run run = startedAndRun();

            assertThat(ratedVacancies()).isEqualTo(100);
            assertThat(model.briefCalls()).isNotEmpty();
            RunAssert.assertThat(run).isOk().hasStopReason(StopReason.LIMIT_VACANCIES);
            assertThat(run.modelCostUsd()).isGreaterThan(new BigDecimal("2.00"));
        }
    }

    @Nested
    class MoneyLimit {

        private static final TokenUsage HALF_A_CENT_ON_HAIKU = new TokenUsage(50_000, 0, 0, 0, 0);

        private static final TokenUsage FREE = new TokenUsage(0, 0, 0, 0, 0);
        private static final TokenUsage EIGHT_CENTS_ON_SONNET = new TokenUsage(40_000, 0, 0, 0, 0);
        private static final Instant A_DAY_LATER = NOW.plus(Duration.ofDays(1));

        private void sonnetRatesWithin(String costUsd) {
            settings.save(AiSettingsFixture.create()
                    .withTier(ModelTier.BALANCED)
                    .withTranslate(false)
                    .withLimits(100, costUsd)
                    .build());
        }

        private void fetchedWithoutCompany(int count) {
            IntStream.range(0, count)
                    .forEach(i -> store(
                            vacancies,
                            journeys.discovered("Senior Software Engineer", null, null, NOW)
                                    .fetched()));
        }

        private void fetchedOfPostingsCompanyADayLater(int count) {
            IntStream.range(0, count)
                    .forEach(i -> store(
                            vacancies,
                            journeys.discovered("Senior Software Engineer", COMPANY_ID, COMPANY, A_DAY_LATER)
                                    .fetched()));
        }

        private List<Integer> ratingBatchSizes() {
            return model.ratingCalls().stream()
                    .map(call -> call.batch().vacancies().size())
                    .toList();
        }

        @Test
        void run_lessLeftAfterFilterThanOneRating_startsNoRatingAndEndsLimit() {
            sonnetRatesWithin("0.01");
            model.then(call -> passingAt(call, HALF_A_CENT_ON_HAIKU));

            Run run = startedAndRun();

            assertThat(model.ratingCalls()).isEmpty();
            RunAssert.assertThat(run).hasMarks(RunMark.LIMIT).hasStopReason(StopReason.LIMIT_COST);
            assertThat(run.modelCostUsd()).isLessThan(new BigDecimal("0.01"));
        }

        @Test
        void run_oneCentForSonnetRating_ratesWhatItAffordsAndEndsUnderLimit() {
            sonnetRatesWithin("0.01");

            Run run = startedAndRun();

            assertThat(ratingBatchSizes()).containsExactly(1);
            RunAssert.assertThat(run).hasMarks(RunMark.LIMIT).hasStopReason(StopReason.LIMIT_COST);
            assertThat(run.modelCostUsd()).isLessThan(new BigDecimal("0.01"));
        }

        @Test
        void run_threeCentsLeftForSonnetRating_takesBatchOfFive() {
            fetchedWithoutCompany(5);
            sonnetRatesWithin("0.03");
            model.then(call -> passingAt(call, FREE));

            startedAndRun();

            assertThat(ratingBatchSizes()).startsWith(5);
        }

        @Test
        void run_costlyFirstBatch_shrinksTheSecond() {
            fetchedWithoutCompany(12);
            sonnetRatesWithin("0.10");
            model.thenRates(call -> costing(FakeEvaluationModel.ratingAll(call), EIGHT_CENTS_ON_SONNET));

            startedAndRun();

            assertThat(ratingBatchSizes()).startsWith(10, 2);
        }

        @Test
        void run_firstCompanyOfFourWithMoneyForThree_startsNoRatingAndEndsLimit() {
            fetchedOfPostingsCompanyADayLater(3);
            sonnetRatesWithin("0.02");

            Run run = startedAndRun();

            assertThat(model.ratingCalls()).isEmpty();
            RunAssert.assertThat(run).hasMarks(RunMark.LIMIT).hasStopReason(StopReason.LIMIT_COST);
            assertThat(run.modelCostUsd()).isLessThan(new BigDecimal("0.02"));
        }

        @Test
        void run_translationEstimatedAboveWhatIsLeft_isNotStartedAndEndsLimit() {
            settings.save(AiSettingsFixture.create()
                    .withTier(ModelTier.QUALITY)
                    .withTranslate(true)
                    .withLimits(100, "0.03")
                    .build());

            Run run = startedAndRun();

            assertThat(model.ratingCalls()).hasSize(1);
            assertThat(model.translationCalls()).isEmpty();
            RunAssert.assertThat(run).hasStopReason(StopReason.LIMIT_COST);
            assertThat(run.modelCostUsd()).isLessThan(new BigDecimal("0.03"));
        }

        @Test
        void run_briefEstimatedAboveWhatIsLeft_isNotStarted() {
            settings.save(AiSettingsFixture.create()
                    .withTier(ModelTier.BALANCED)
                    .withBriefs(true)
                    .withTranslate(false)
                    .withLimits(100, "0.05")
                    .build());

            Run run = startedAndRun();

            assertThat(model.briefCalls()).isEmpty();
            VacancyAssert.assertThat(vacancies.get(posting)).hasStatus(VacancyStatus.NEW);
            RunAssert.assertThat(run)
                    .hasStopReason(StopReason.LIMIT_COST)
                    .hasStepCounters(new BuiltInCounters(2, 0, 0, 2, 0, 0, 0, 0, 0, 2));
        }
    }

    @Nested
    class TwoProviders {

        private static final TokenUsage EIGHT_TENTHS_OF_A_CENT_ON_HAIKU = new TokenUsage(80_000, 0, 0, 0, 0);
        private static final TokenUsage TWO_SEARCHES = new TokenUsage(1_000, 200, 0, 0, 2);
        private static final OfferedModel TERRA = OfferedModelFixture.of(
                        ModelTableFixture.TERRA, "GPT-6.1 Terra", "gpt")
                .build();

        private BuiltInEvaluationService overBoth;

        @BeforeEach
        void keyAndModelsOfBoth() {
            keys.save(ModelKeyFixture.create().withProvider(ProviderKind.OPENAI).build());
            catalog.offers(List.of(HAIKU, TERRA));
            overBoth = serviceOver(
                    model, new FakeModelTables(ModelTableFixture.create().build(), ModelTableFixture.openAi()));
            model.thenBriefs(call -> searched(plainBrief(call)));
        }

        private static BriefReply searched(BriefReply reply) {
            return new BriefReply.Written(((BriefReply.Written) reply).brief(), TWO_SEARCHES);
        }

        private void filterOnAnthropicAndTheRestOnOpenAi(String costUsd) {
            ModelRef haiku = ModelRefFixture.anthropic(ModelTableFixture.HAIKU);
            ModelRef terra = ModelRefFixture.openAi(ModelTableFixture.TERRA);
            settings.save(AiSettingsFixture.create()
                    .with(AiTask.HARD_RULES, new TaskChoice.Fixed(haiku, Effort.LOW))
                    .with(AiTask.RATING, new TaskChoice.Fixed(terra, Effort.LOW))
                    .with(AiTask.COMPANY_BRIEFS, new TaskChoice.Fixed(terra, Effort.LOW))
                    .withTranslate(false)
                    .withLimits(100, costUsd)
                    .build());
        }

        private void filterAndTheRestOnOpenAi() {
            ModelRef terra = ModelRefFixture.openAi(ModelTableFixture.TERRA);
            settings.save(AiSettingsFixture.create()
                    .with(AiTask.HARD_RULES, new TaskChoice.Fixed(terra, Effort.LOW))
                    .with(AiTask.REJECTION_CHECK, new TaskChoice.Fixed(terra, Effort.LOW))
                    .with(AiTask.RATING, new TaskChoice.Fixed(terra, Effort.LOW))
                    .with(AiTask.COMPANY_BRIEFS, new TaskChoice.Fixed(terra, Effort.LOW))
                    .withTranslate(false)
                    .build());
        }

        private Run ran() {
            String runId = overBoth.start();
            executor.runAll();
            return runs.get(runId);
        }

        @Test
        void run_modelsOfBothProviders_costsBothAndTheSearches() {
            filterOnAnthropicAndTheRestOnOpenAi("1.00");

            Run run = ran();

            RunAssert.assertThat(run).isOk();
            assertThat(model.ratingCalls())
                    .singleElement()
                    .satisfies(call -> assertThat(call.target().provider()).isEqualTo(ProviderKind.OPENAI));
            assertThat(run.modelCostUsd()).isEqualByComparingTo("0.0242");
        }

        @Test
        void run_openAiKeyAlone_evaluatesWithIt() {
            keys.delete(ProviderKind.ANTHROPIC);
            filterAndTheRestOnOpenAi();

            Run run = ran();

            RunAssert.assertThat(run).isOk();
            assertThat(model.ratingCalls())
                    .singleElement()
                    .satisfies(call -> assertThat(call.target().provider()).isEqualTo(ProviderKind.OPENAI));
        }

        @Test
        void run_lessMoneyThanOneRatingOnOpenAi_endsAtTheLimit() {
            filterOnAnthropicAndTheRestOnOpenAi("0.01");
            model.then(call -> passingAt(call, EIGHT_TENTHS_OF_A_CENT_ON_HAIKU));

            Run run = ran();

            assertThat(model.ratingCalls()).isEmpty();
            RunAssert.assertThat(run).hasStopReason(StopReason.LIMIT_COST);
        }
    }
}
