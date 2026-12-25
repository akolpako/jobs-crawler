package io.github.akolpako.jobscrawler.adapter.out.model;

import static org.assertj.core.api.Assertions.assertThat;

import io.github.akolpako.jobscrawler.application.port.out.cv.CvFitCall;
import io.github.akolpako.jobscrawler.application.port.out.cv.CvFitReply;
import io.github.akolpako.jobscrawler.application.port.out.cv.CvReviewCall;
import io.github.akolpako.jobscrawler.application.port.out.cv.CvReviewReply;
import io.github.akolpako.jobscrawler.application.port.out.cv.FitVacancy;
import io.github.akolpako.jobscrawler.application.port.out.evaluation.ModelTarget;
import io.github.akolpako.jobscrawler.application.port.out.model.CallCancel;
import io.github.akolpako.jobscrawler.domain.fixture.CvRecommendationFixture;
import io.github.akolpako.jobscrawler.domain.fixture.FitKeywordFixture;
import io.github.akolpako.jobscrawler.domain.fixture.FitRecommendationFixture;
import io.github.akolpako.jobscrawler.domain.fixture.ModelKeyFixture;
import io.github.akolpako.jobscrawler.domain.fixture.ModelTableFixture;
import io.github.akolpako.jobscrawler.domain.model.Effort;
import io.github.akolpako.jobscrawler.domain.model.ProviderKind;
import io.github.akolpako.jobscrawler.domain.shared.MainLanguage;
import java.util.List;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.json.JsonMapper;

class ModelCvAdviceTest {

    private static final JsonMapper JSON = JsonMapper.builder().build();
    private static final ModelTarget TARGET = new ModelTarget(
            ProviderKind.ANTHROPIC,
            ModelKeyFixture.create().build().access(),
            ModelTableFixture.SONNET,
            Effort.LOW,
            true,
            false,
            CallCancel.NEVER);
    private static final String CV_TEXT = "Alex Example\n[email]\nSenior Java Engineer at Example Systems AG";
    private static final CvReviewCall REVIEW =
            new CvReviewCall(TARGET, "Recommend.", CV_TEXT, List.of(), MainLanguage.RU, List.of());
    private static final CvFitCall FIT = new CvFitCall(
            TARGET,
            "Fit.",
            CV_TEXT,
            new FitVacancy("Kotlin Engineer", "Example Payments AG", "Bern", "Experience with Kotlin."),
            List.of(),
            MainLanguage.EN,
            List.of());

    private final RecordingClient client = new RecordingClient();
    private final ModelCvAdvice advice = new ModelCvAdvice(new ProviderClients(List.of(client)), JSON);

    @Test
    void review_sendsGuideThenCachedCvAndForcedTool() {
        advice.review(REVIEW);

        ProviderRequest request = client.request();
        assertThat(request.system())
                .containsExactly(
                        new SystemBlock("Recommend.", false),
                        new SystemBlock(
                                "The text of the CV, as a parser reads it:\n<cv>\n" + CV_TEXT + "\n</cv>", true));
        assertThat(request.turns())
                .singleElement()
                .extracting(ProviderTurn::text)
                .asString()
                .contains("ru");
        assertThat(request.maxTokens()).isEqualTo(16_000);
        assertThat(request.tool().name()).isEqualTo("submit_cv_review");
        assertThat(request.tool().forced()).isTrue();
        assertThat(request.tool().schema()).isEqualTo(Schemas.read("submit_cv_review"));
    }

    @Test
    void review_answer_readAsRecommendations() {
        client.answers(JSON.readTree("""
                {"recommendations": [{"area": "headline", "priority": "high",
                  "cvQuote": "Senior Java Engineer at Example Systems AG", "problem": "The headline names no skill",
                  "suggestion": "Name your main skill next to your role"}]}"""));

        CvReviewReply reply = advice.review(REVIEW);

        assertThat(reply)
                .isInstanceOfSatisfying(
                        CvReviewReply.Answered.class,
                        answered -> assertThat(answered.recommendations())
                                .containsExactly(
                                        CvRecommendationFixture.create().build()));
    }

    @Test
    void review_unknownArea_isMalformed() {
        client.answers(JSON.readTree("""
                {"recommendations": [{"area": "hobbies", "priority": "high",
                  "cvQuote": "", "problem": "p", "suggestion": "s"}]}"""));

        CvReviewReply reply = advice.review(REVIEW);

        assertThat(reply)
                .isInstanceOfSatisfying(
                        CvReviewReply.Malformed.class,
                        malformed -> assertThat(malformed.problem()).isEqualTo("Unknown CvArea hobbies"));
    }

    @Test
    void review_noToolCall_isMalformed() {
        CvReviewReply reply = advice.review(REVIEW);

        assertThat(reply)
                .isInstanceOfSatisfying(
                        CvReviewReply.Malformed.class,
                        malformed -> assertThat(malformed.problem())
                                .isEqualTo("You ended your turn (end_turn) without calling the tool submit_cv_review"));
    }

    @Test
    void fit_sendsTheVacancyInTheMessage() {
        advice.fit(FIT);

        ProviderRequest request = client.request();
        assertThat(request.turns())
                .singleElement()
                .extracting(ProviderTurn::text)
                .asString()
                .contains("Kotlin Engineer", "Example Payments AG", "<vacancy>\nExperience with Kotlin.\n</vacancy>");
        assertThat(request.tool().schema()).isEqualTo(Schemas.read("submit_cv_fit"));
    }

    @Test
    void fit_answer_readAsKeywordsAndRecommendations() {
        client.answers(JSON.readTree("""
                {"keywords": [{"term": "Kotlin", "alsoAs": ["Kotlin/JVM"], "importance": "required",
                   "vacancyQuote": "Experience with Kotlin"}],
                 "recommendations": [{"kind": "add_if_true", "priority": "medium",
                   "vacancyQuote": "Experience with Kotlin", "cvQuote": "",
                   "suggestion": "Put the JVM languages you used first"}]}"""));

        CvFitReply reply = advice.fit(FIT);

        assertThat(reply).isInstanceOfSatisfying(CvFitReply.Answered.class, answered -> {
            assertThat(answered.keywords())
                    .containsExactly(FitKeywordFixture.create().build());
            assertThat(answered.recommendations())
                    .containsExactly(
                            FitRecommendationFixture.create().addIfTrue().build());
        });
    }
}
