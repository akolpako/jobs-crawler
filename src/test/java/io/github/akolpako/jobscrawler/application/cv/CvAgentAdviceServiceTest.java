package io.github.akolpako.jobscrawler.application.cv;

import static io.github.akolpako.jobscrawler.application.fake.StoredVacancies.store;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import io.github.akolpako.jobscrawler.application.fake.FakeCvFitRepository;
import io.github.akolpako.jobscrawler.application.fake.FakeCvRepository;
import io.github.akolpako.jobscrawler.application.fake.FakeSettingsRepository;
import io.github.akolpako.jobscrawler.application.fake.FakeVacancyRepository;
import io.github.akolpako.jobscrawler.application.fake.MutableClock;
import io.github.akolpako.jobscrawler.application.port.in.cv.CvGuideKind;
import io.github.akolpako.jobscrawler.application.port.in.cv.CvMissingException;
import io.github.akolpako.jobscrawler.domain.cv.advice.CvFitAdvice;
import io.github.akolpako.jobscrawler.domain.cv.advice.CvReview;
import io.github.akolpako.jobscrawler.domain.fixture.CvExtractFixture;
import io.github.akolpako.jobscrawler.domain.fixture.CvFitAdviceFixture;
import io.github.akolpako.jobscrawler.domain.fixture.CvFixture;
import io.github.akolpako.jobscrawler.domain.fixture.CvRecommendationFixture;
import io.github.akolpako.jobscrawler.domain.fixture.CvReviewFixture;
import io.github.akolpako.jobscrawler.domain.fixture.FitKeywordFixture;
import io.github.akolpako.jobscrawler.domain.fixture.FitRecommendationFixture;
import io.github.akolpako.jobscrawler.domain.fixture.SettingsFixture;
import io.github.akolpako.jobscrawler.domain.fixture.VacancyFixture;
import io.github.akolpako.jobscrawler.domain.shared.IllegalTransitionException;
import io.github.akolpako.jobscrawler.domain.shared.InvalidValueException;
import io.github.akolpako.jobscrawler.domain.shared.MainLanguage;
import io.github.akolpako.jobscrawler.domain.vacancy.Vacancy;
import io.github.akolpako.jobscrawler.domain.vacancy.VacancyStatus;
import java.time.Instant;
import java.util.List;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class CvAgentAdviceServiceTest {

    private static final Instant NOW = Instant.parse("2026-12-06T10:00:00Z");
    private static final String MODEL = "claude-sonnet-5-5";
    private static final String KOTLIN_TEXT = "We build payment systems. Experience with Kotlin is a must.";
    private static final String NOT_IN_CV = "Lead Architect at Made Up Corp";
    private static final String CONTACTS_LINE = "alex@example.com";
    private static final String CV_WITH_CONTACTS =
            "Alex Example\n" + CONTACTS_LINE + "\nSenior Java Engineer at Example Systems AG\n";

    private final FakeCvRepository records = new FakeCvRepository();
    private final FakeCvFitRepository fits = new FakeCvFitRepository();
    private final FakeVacancyRepository vacancies = new FakeVacancyRepository();
    private final FakeSettingsRepository settings = new FakeSettingsRepository();
    private final CvAgentAdviceService service = new CvAgentAdviceService(
            new CvAdviceStores(records, fits, vacancies, settings), new CvGuides(), new MutableClock(NOW));

    private void storedCv() {
        records.save(CvFixture.create()
                .withExtract(
                        CvExtractFixture.create().withText(CV_WITH_CONTACTS).build())
                .build());
    }

    private Vacancy shortlisted() {
        return store(vacancies, VacancyFixture.create().withText(KOTLIN_TEXT).decided(VacancyStatus.SHORTLISTED));
    }

    @Test
    void mainLanguage_isTheLanguageOfTheSettings() {
        settings.replace(SettingsFixture.create().withLanguage(MainLanguage.RU).build());

        assertThat(service.mainLanguage()).isEqualTo(MainLanguage.RU);
    }

    @Test
    void guide_review_isTheGuideOfTheServersOwnCall() {
        String guide = service.guide(CvGuideKind.REVIEW);

        assertThat(guide).isEqualTo(new CvGuides().review());
    }

    @Test
    void guide_fit_isTheGuideOfTheServersOwnCall() {
        String guide = service.guide(CvGuideKind.FIT);

        assertThat(guide).isEqualTo(new CvGuides().fit());
    }

    @Nested
    class SubmitReview {

        @Test
        void submitReview_checkedRecommendations_storesThemByTheAgent() {
            storedCv();

            service.submitReview(MODEL, List.of(CvRecommendationFixture.create().build()));

            assertThat(records.find().orElseThrow().review())
                    .isEqualTo(CvReviewFixture.create().byAgent().withAt(NOW).build());
        }

        @Test
        void submitReview_quoteOfContactsTheServerLabelsForItsModel_isAccepted() {
            storedCv();

            CvReview review = service.submitReview(
                    MODEL,
                    List.of(CvRecommendationFixture.create()
                            .withCvQuote(CONTACTS_LINE)
                            .build()));

            assertThat(review.recommendations())
                    .singleElement()
                    .extracting("cvQuote")
                    .isEqualTo(CONTACTS_LINE);
        }

        @Test
        void submitReview_quoteNotInCv_refusesNamingTheItemAndKeepsTheStoredOnes() {
            records.save(CvFixture.create()
                    .withReview(CvReviewFixture.create().build())
                    .build());

            assertThatThrownBy(() -> service.submitReview(
                            MODEL,
                            List.of(
                                    CvRecommendationFixture.create().build(),
                                    CvRecommendationFixture.create()
                                            .withCvQuote(NOT_IN_CV)
                                            .build())))
                    .isInstanceOf(InvalidValueException.class)
                    .hasMessage("The server refused the recommendations, none is stored; correct them and submit "
                            + "all again: recommendation 2: the CV quote is not in the CV");
            assertThat(records.find().orElseThrow().review())
                    .isEqualTo(CvReviewFixture.create().build());
        }

        @Test
        void submitReview_numberNotInCv_refuses() {
            storedCv();

            assertThatThrownBy(() -> service.submitReview(
                            MODEL,
                            List.of(CvRecommendationFixture.create()
                                    .withSuggestion("Say you cut the build time by 40%")
                                    .build())))
                    .isInstanceOf(InvalidValueException.class)
                    .hasMessageEndingWith(
                            "recommendation 1: the suggestion states the number 40, which is not in " + "the CV");
        }

        @Test
        void submitReview_noCv_refuses() {
            assertThatThrownBy(() -> service.submitReview(MODEL, List.of()))
                    .isInstanceOf(CvMissingException.class)
                    .hasMessage("No CV is uploaded");
        }

        @Test
        void submitReview_cvWithoutText_refuses() {
            records.save(CvFixture.create()
                    .withExtract(CvExtractFixture.create().withText("").build())
                    .build());

            assertThatThrownBy(() -> service.submitReview(MODEL, List.of()))
                    .isInstanceOf(InvalidValueException.class)
                    .hasMessage("The CV has no text a model could read");
        }

        @ParameterizedTest
        @ValueSource(ints = {0, 101})
        void submitReview_modelBlankOrTooLong_refuses(int length) {
            storedCv();

            assertThatThrownBy(() -> service.submitReview("m".repeat(length), List.of()))
                    .isInstanceOf(InvalidValueException.class)
                    .hasMessage("model: the exact id of the model you run on, at most 100 characters");
        }
    }

    @Nested
    class SubmitFit {

        @Test
        void submitFit_checkedAnswer_storesItByTheAgent() {
            storedCv();
            Vacancy vacancy = shortlisted();

            service.submitFit(
                    vacancy.id(),
                    MODEL,
                    List.of(FitKeywordFixture.create().build()),
                    List.of(FitRecommendationFixture.create().build()));

            assertThat(fits.find(vacancy.id()).orElseThrow())
                    .usingRecursiveComparison()
                    .ignoringFields("version")
                    .isEqualTo(CvFitAdviceFixture.create()
                            .withVacancyId(vacancy.id())
                            .byAgent()
                            .withAt(NOW)
                            .build());
        }

        @Test
        void submitFit_overStoredOnes_replacesThem() {
            storedCv();
            Vacancy vacancy = shortlisted();
            fits.save(CvFitAdviceFixture.create().withVacancyId(vacancy.id()).build());

            CvFitAdvice stored = service.submitFit(vacancy.id(), MODEL, List.of(), List.of());

            assertThat(fits.find(vacancy.id()).orElseThrow()).isEqualTo(stored);
        }

        @Test
        void submitFit_vacancyQuoteNotInVacancy_refusesAndStoresNothing() {
            storedCv();
            Vacancy vacancy = shortlisted();

            assertThatThrownBy(() -> service.submitFit(
                            vacancy.id(),
                            MODEL,
                            List.of(FitKeywordFixture.create()
                                    .withVacancyQuote("Experience with Scala")
                                    .build()),
                            List.of(FitRecommendationFixture.create()
                                    .addIfTrue()
                                    .withCvQuote(NOT_IN_CV)
                                    .build())))
                    .isInstanceOf(InvalidValueException.class)
                    .hasMessageEndingWith("keyword 1: the vacancy quote is not in the vacancy; recommendation 1: "
                            + "add_if_true quotes no line of the CV: the CV does not show it");
            assertThat(fits.find(vacancy.id())).isEmpty();
        }

        @Test
        void submitFit_vacancyNotInPrepare_refuses() {
            storedCv();
            Vacancy applied = store(vacancies, VacancyFixture.create().decided(VacancyStatus.APPLIED));

            assertThatThrownBy(() -> service.submitFit(applied.id(), MODEL, List.of(), List.of()))
                    .isInstanceOf(IllegalTransitionException.class)
                    .hasMessage("Recommendations for a vacancy are written only in Prepare; status: Applied");
        }

        @Test
        void submitFit_noCv_refuses() {
            Vacancy vacancy = shortlisted();

            assertThatThrownBy(() -> service.submitFit(vacancy.id(), MODEL, List.of(), List.of()))
                    .isInstanceOf(CvMissingException.class);
        }
    }
}
