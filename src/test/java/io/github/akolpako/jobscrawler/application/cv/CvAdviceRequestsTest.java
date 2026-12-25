package io.github.akolpako.jobscrawler.application.cv;

import static io.github.akolpako.jobscrawler.application.fake.StoredVacancies.store;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import io.github.akolpako.jobscrawler.adapter.out.model.RequestRecorder;
import io.github.akolpako.jobscrawler.application.fake.FakeModelTables;
import io.github.akolpako.jobscrawler.domain.fixture.AiSettingsFixture;
import io.github.akolpako.jobscrawler.domain.fixture.OfferedModelFixture;
import io.github.akolpako.jobscrawler.domain.fixture.VacancyFixture;
import io.github.akolpako.jobscrawler.domain.model.ModelTier;
import io.github.akolpako.jobscrawler.domain.shared.InvalidValueException;
import io.github.akolpako.jobscrawler.domain.vacancy.VacancyStatus;
import java.util.List;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;

class CvAdviceRequestsTest extends CvAdviceHarness {

    private static final String HAIKU_5_5 = "claude-haiku-5-5";
    private static final String HAIKU_4_5 = "claude-haiku-4-5-20251001";
    private static final String SONNET_5_5 = "claude-sonnet-5-5";
    private static final String SONNET_5 = "claude-sonnet-5";
    private static final String OPUS_5_5 = "claude-opus-5-5";
    private static final String OPUS_5 = "claude-opus-5";
    private static final String NOT_IN_TABLE = "claude-sonnet-5-9";
    private static final List<String> NEWEST = List.of(HAIKU_5_5, SONNET_5_5, OPUS_5_5);
    private static final List<String> OLDER = List.of(HAIKU_4_5, SONNET_5, OPUS_5);

    private final RequestRecorder recorder = new RequestRecorder();
    private final CvAdviceService recorded =
            serviceOver(recorder.cvAdvice(), new FakeModelTables(RequestRecorder.shippedTable()));

    private void offers(List<String> ids) {
        catalog.offers(ids.stream()
                .map(id -> OfferedModelFixture.of(id, id, id.split("-")[1]).build())
                .toList());
    }

    private void reviewAndFit() {
        String vacancy = store(vacancies, VacancyFixture.create().decided(VacancyStatus.SHORTLISTED))
                .id();
        recorded.startReview();
        executor.runAll();
        recorded.startFit(vacancy);
        executor.runAll();
    }

    static Stream<Arguments> choices() {
        return Stream.of(
                Arguments.of("economy", AiSettingsFixture.create().withTier(ModelTier.ECONOMY), NEWEST, """
                        1 x submit_cv_review claude-sonnet-5-5 high asked 16000 [guide CV_REVIEW | The text of the*]
                        1 x submit_cv_fit claude-sonnet-5-5 high asked 16000 [guide CV_FIT | The text of the*]
                        """),
                Arguments.of("balanced", AiSettingsFixture.create().withTier(ModelTier.BALANCED), NEWEST, """
                        1 x submit_cv_review claude-opus-5-5 medium asked 16000 [guide CV_REVIEW | The text of the*]
                        1 x submit_cv_fit claude-opus-5-5 medium asked 16000 [guide CV_FIT | The text of the*]
                        """),
                Arguments.of("quality", AiSettingsFixture.create().withTier(ModelTier.QUALITY), NEWEST, """
                        1 x submit_cv_review claude-opus-5-5 medium asked 16000 [guide CV_REVIEW | The text of the*]
                        1 x submit_cv_fit claude-opus-5-5 medium asked 16000 [guide CV_FIT | The text of the*]
                        """),
                Arguments.of("economy, older", AiSettingsFixture.create().withTier(ModelTier.ECONOMY), OLDER, """
                        1 x submit_cv_review claude-sonnet-5 high forced 16000 [guide CV_REVIEW | The text of the*]
                        1 x submit_cv_fit claude-sonnet-5 high forced 16000 [guide CV_FIT | The text of the*]
                        """),
                Arguments.of("balanced, older", AiSettingsFixture.create().withTier(ModelTier.BALANCED), OLDER, """
                        1 x submit_cv_review claude-opus-5 high forced 16000 [guide CV_REVIEW | The text of the*]
                        1 x submit_cv_fit claude-opus-5 high forced 16000 [guide CV_FIT | The text of the*]
                        """),
                Arguments.of("by hand", AiSettingsFixture.create().withModels(OPUS_5_5, HAIKU_5_5), NEWEST, """
                        1 x submit_cv_review claude-haiku-5-5 medium forced 16000 [guide CV_REVIEW | The text of the*]
                        1 x submit_cv_fit claude-haiku-5-5 medium forced 16000 [guide CV_FIT | The text of the*]
                        """),
                Arguments.of(
                        "by hand, not in the table",
                        AiSettingsFixture.create().withModels(HAIKU_5_5, NOT_IN_TABLE),
                        List.of(NOT_IN_TABLE),
                        """
                        1 x submit_cv_review claude-sonnet-5-9 default forced 16000 [guide CV_REVIEW | The text of the*]
                        1 x submit_cv_fit claude-sonnet-5-9 default forced 16000 [guide CV_FIT | The text of the*]
                        """));
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("choices")
    void start_choiceOfModels_asksTheLargeOneOfTheAdvice(
            String name, AiSettingsFixture chosen, List<String> ids, String expected) {
        offers(ids);
        settings.save(chosen.build());

        reviewAndFit();

        assertThat(recorder.requests()).isEqualTo(expected);
    }

    @Test
    void start_anotherChoiceForEachTask_asksEachItsOwn() {
        offers(NEWEST);
        settings.save(AiSettingsFixture.differentPerTask().build());

        reviewAndFit();

        assertThat(recorder.requests()).isEqualTo("""
                        1 x submit_cv_review claude-opus-5-5 xhigh asked 32000 [guide CV_REVIEW | The text of the*]
                        1 x submit_cv_fit claude-opus-5-5 medium asked 16000 [guide CV_FIT | The text of the*]
                        """);
    }

    @Test
    void start_otherSwitchesOff_asksTheSame() {
        offers(NEWEST);
        settings.save(AiSettingsFixture.create()
                .withTier(ModelTier.BALANCED)
                .withBriefs(false)
                .withTranslate(false)
                .build());

        reviewAndFit();

        assertThat(recorder.requests()).isEqualTo("""
                        1 x submit_cv_review claude-opus-5-5 medium asked 16000 [guide CV_REVIEW | The text of the*]
                        1 x submit_cv_fit claude-opus-5-5 medium asked 16000 [guide CV_FIT | The text of the*]
                        """);
    }

    @Test
    void startReview_adviceOff_asksNothing() {
        offers(NEWEST);
        settings.save(AiSettingsFixture.create().withCvAdvice(false).build());

        assertThatThrownBy(recorded::startReview).isInstanceOf(InvalidValueException.class);

        assertThat(recorder.requests()).isEmpty();
    }
}
