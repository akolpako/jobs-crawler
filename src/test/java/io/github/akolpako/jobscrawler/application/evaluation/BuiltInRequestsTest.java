package io.github.akolpako.jobscrawler.application.evaluation;

import static io.github.akolpako.jobscrawler.application.fake.StoredVacancies.store;
import static org.assertj.core.api.Assertions.assertThat;

import io.github.akolpako.jobscrawler.adapter.out.model.RequestRecorder;
import io.github.akolpako.jobscrawler.application.fake.FakeModelTables;
import io.github.akolpako.jobscrawler.domain.fixture.AiSettingsFixture;
import io.github.akolpako.jobscrawler.domain.fixture.CompanyFixture;
import io.github.akolpako.jobscrawler.domain.fixture.OfferedModelFixture;
import io.github.akolpako.jobscrawler.domain.model.AiTask;
import io.github.akolpako.jobscrawler.domain.model.Effort;
import io.github.akolpako.jobscrawler.domain.model.ModelTier;
import io.github.akolpako.jobscrawler.domain.model.OfferedModel;
import java.util.List;
import java.util.stream.IntStream;
import java.util.stream.Stream;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;

class BuiltInRequestsTest extends BuiltInHarness {

    private static final String HAIKU_5_5 = "claude-haiku-5-5";
    private static final String HAIKU_4_5 = "claude-haiku-4-5-20251001";
    private static final String SONNET_5_5 = "claude-sonnet-5-5";
    private static final String SONNET_5 = "claude-sonnet-5";
    private static final String OPUS_5_5 = "claude-opus-5-5";
    private static final String OPUS_5 = "claude-opus-5";
    private static final String OPUS_5_6 = "claude-opus-5-6";
    private static final String NOT_IN_TABLE = "claude-sonnet-5-9";
    private static final List<String> NEWEST = List.of(HAIKU_5_5, SONNET_5_5, OPUS_5_5, OPUS_5_6);
    private static final List<String> OLDER = List.of(HAIKU_4_5, SONNET_5, OPUS_5);

    private final RequestRecorder recorder = new RequestRecorder();
    private final BuiltInEvaluationService recorded =
            serviceOver(recorder.evaluation(), new FakeModelTables(RequestRecorder.shippedTable()));

    @BeforeEach
    void twelveVacanciesWithOneToReject() {
        companies.insert(
                CompanyFixture.create().unsaved().withAliases("Example Post").build());
        IntStream.range(0, 10).forEach(n -> posted("Software Engineer " + n));
        posted(RequestRecorder.REJECTED_ROLE + " Software Engineer");
    }

    private void posted(String role) {
        store(vacancies, journeys.discovered(role, "c1", "Example Post", NOW).fetched());
    }

    private static List<OfferedModel> offered(List<String> ids) {
        return ids.stream()
                .map(id -> OfferedModelFixture.of(id, id, id.split("-")[1]).build())
                .toList();
    }

    private static AiSettingsFixture allOn() {
        return AiSettingsFixture.create().withBriefs(true).withLimits(50, "0");
    }

    private void run(AiSettingsFixture chosen) {
        settings.save(chosen.build());
        recorded.start();
        executor.runAll();
    }

    static Stream<Arguments> choices() {
        return Stream.of(
                Arguments.of("economy", allOn().withTier(ModelTier.ECONOMY), NEWEST, """
                        1 x submit_filter claude-haiku-5-5 medium forced 4000 [guide FILTER | The criteria of the*] vacancies 10
                        1 x submit_filter_check claude-haiku-5-5 medium forced 4000 [guide FILTER_CHECK | The notes of the*] vacancies 1 claims 1
                        1 x submit_filter claude-haiku-5-5 medium forced 4000 [guide FILTER | The criteria of the*] vacancies 2
                        1 x submit_rating claude-haiku-5-5 medium asked 24000 [guide RATING | On the hard rules: | The criteria of the*] vacancies 10
                        1 x save_brief claude-haiku-5-5 medium asked 4000 searches 3 [guide BRIEF*]
                        11 x save_translation claude-haiku-5-5 medium forced 6000 [guide TRANSLATION*]
                        1 x submit_rating claude-haiku-5-5 medium asked 24000 [guide RATING | On the hard rules: | The criteria of the*] vacancies 1
                        """),
                Arguments.of("balanced", allOn().withTier(ModelTier.BALANCED), NEWEST, """
                        1 x submit_filter claude-haiku-5-5 medium forced 4000 [guide FILTER | The criteria of the*] vacancies 10
                        1 x submit_filter_check claude-haiku-5-5 medium forced 4000 [guide FILTER_CHECK | The notes of the*] vacancies 1 claims 1
                        1 x submit_filter claude-haiku-5-5 medium forced 4000 [guide FILTER | The criteria of the*] vacancies 2
                        1 x submit_rating claude-sonnet-5-5 high asked 8000 [guide RATING | The criteria of the*] vacancies 10
                        1 x save_brief claude-sonnet-5-5 high asked 4000 searches 3 [guide BRIEF*]
                        11 x save_translation claude-haiku-5-5 medium forced 6000 [guide TRANSLATION*]
                        1 x submit_rating claude-sonnet-5-5 high asked 8000 [guide RATING | The criteria of the*] vacancies 1
                        """),
                Arguments.of("quality", allOn().withTier(ModelTier.QUALITY), NEWEST, """
                        1 x submit_filter claude-sonnet-5-5 high asked 4000 [guide FILTER | The criteria of the*] vacancies 10
                        1 x submit_filter_check claude-sonnet-5-5 high asked 4000 [guide FILTER_CHECK | The notes of the*] vacancies 1 claims 1
                        1 x submit_filter claude-sonnet-5-5 high asked 4000 [guide FILTER | The criteria of the*] vacancies 2
                        1 x submit_rating claude-opus-5-5 medium asked 8000 [guide RATING | The criteria of the*] vacancies 10
                        1 x save_brief claude-opus-5-5 medium asked 4000 searches 3 [guide BRIEF*]
                        11 x save_translation claude-sonnet-5-5 high asked 6000 [guide TRANSLATION*]
                        1 x submit_rating claude-opus-5-5 medium asked 8000 [guide RATING | The criteria of the*] vacancies 1
                        """),
                Arguments.of("economy, older", allOn().withTier(ModelTier.ECONOMY), OLDER, """
                        1 x submit_filter claude-haiku-4-5-20251001 default forced 4000 [guide FILTER | The criteria of the*] vacancies 10
                        1 x submit_filter_check claude-haiku-4-5-20251001 default forced 4000 [guide FILTER_CHECK | The notes of the*] vacancies 1 claims 1
                        1 x submit_filter claude-haiku-4-5-20251001 default forced 4000 [guide FILTER | The criteria of the*] vacancies 2
                        1 x submit_rating claude-haiku-4-5-20251001 default forced 8000 [guide RATING | The criteria of the*] vacancies 10
                        1 x save_brief claude-haiku-4-5-20251001 default asked 4000 searches 3 [guide BRIEF*]
                        11 x save_translation claude-haiku-4-5-20251001 default forced 6000 [guide TRANSLATION*]
                        1 x submit_rating claude-haiku-4-5-20251001 default forced 8000 [guide RATING | The criteria of the*] vacancies 1
                        """),
                Arguments.of("balanced, older", allOn().withTier(ModelTier.BALANCED), OLDER, """
                        1 x submit_filter claude-haiku-4-5-20251001 default forced 4000 [guide FILTER | The criteria of the*] vacancies 10
                        1 x submit_filter_check claude-haiku-4-5-20251001 default forced 4000 [guide FILTER_CHECK | The notes of the*] vacancies 1 claims 1
                        1 x submit_filter claude-haiku-4-5-20251001 default forced 4000 [guide FILTER | The criteria of the*] vacancies 2
                        1 x submit_rating claude-sonnet-5 high forced 8000 [guide RATING | The criteria of the*] vacancies 10
                        1 x save_brief claude-sonnet-5 high asked 4000 searches 3 [guide BRIEF*]
                        11 x save_translation claude-haiku-4-5-20251001 default forced 6000 [guide TRANSLATION*]
                        1 x submit_rating claude-sonnet-5 high forced 8000 [guide RATING | The criteria of the*] vacancies 1
                        """),
                Arguments.of("quality, older", allOn().withTier(ModelTier.QUALITY), OLDER, """
                        1 x submit_filter claude-sonnet-5 high forced 4000 [guide FILTER | The criteria of the*] vacancies 10
                        1 x submit_filter_check claude-sonnet-5 high forced 4000 [guide FILTER_CHECK | The notes of the*] vacancies 1 claims 1
                        1 x submit_filter claude-sonnet-5 high forced 4000 [guide FILTER | The criteria of the*] vacancies 2
                        1 x submit_rating claude-opus-5 high forced 8000 [guide RATING | The criteria of the*] vacancies 10
                        1 x save_brief claude-opus-5 high asked 4000 searches 3 [guide BRIEF*]
                        11 x save_translation claude-sonnet-5 high forced 6000 [guide TRANSLATION*]
                        1 x submit_rating claude-opus-5 high forced 8000 [guide RATING | The criteria of the*] vacancies 1
                        """),
                Arguments.of("by hand", allOn().withModels(HAIKU_5_5, OPUS_5_6), NEWEST, """
                        1 x submit_filter claude-haiku-5-5 medium forced 4000 [guide FILTER | The criteria of the*] vacancies 10
                        1 x submit_filter_check claude-haiku-5-5 medium forced 4000 [guide FILTER_CHECK | The notes of the*] vacancies 1 claims 1
                        1 x submit_filter claude-haiku-5-5 medium forced 4000 [guide FILTER | The criteria of the*] vacancies 2
                        1 x submit_rating claude-opus-5-6 medium asked 8000 [guide RATING | The criteria of the*] vacancies 10
                        1 x save_brief claude-opus-5-6 medium asked 4000 searches 3 [guide BRIEF*]
                        11 x save_translation claude-haiku-5-5 medium forced 6000 [guide TRANSLATION*]
                        1 x submit_rating claude-opus-5-6 medium asked 8000 [guide RATING | The criteria of the*] vacancies 1
                        """),
                Arguments.of("by hand, Haiku rates", allOn().withModels(SONNET_5_5, HAIKU_5_5), NEWEST, """
                        1 x submit_filter claude-sonnet-5-5 high asked 4000 [guide FILTER | The criteria of the*] vacancies 10
                        1 x submit_filter_check claude-sonnet-5-5 high asked 4000 [guide FILTER_CHECK | The notes of the*] vacancies 1 claims 1
                        1 x submit_filter claude-sonnet-5-5 high asked 4000 [guide FILTER | The criteria of the*] vacancies 2
                        1 x submit_rating claude-haiku-5-5 medium asked 24000 [guide RATING | On the hard rules: | The criteria of the*] vacancies 10
                        1 x save_brief claude-haiku-5-5 medium asked 4000 searches 3 [guide BRIEF*]
                        11 x save_translation claude-sonnet-5-5 high asked 6000 [guide TRANSLATION*]
                        1 x submit_rating claude-haiku-5-5 medium asked 24000 [guide RATING | On the hard rules: | The criteria of the*] vacancies 1
                        """),
                Arguments.of(
                        "by hand, not in the table",
                        allOn().withModels(NOT_IN_TABLE, NOT_IN_TABLE),
                        List.of(NOT_IN_TABLE),
                        """
                        1 x submit_filter claude-sonnet-5-9 default forced 4000 [guide FILTER | The criteria of the*] vacancies 10
                        1 x submit_filter_check claude-sonnet-5-9 default forced 4000 [guide FILTER_CHECK | The notes of the*] vacancies 1 claims 1
                        1 x submit_filter claude-sonnet-5-9 default forced 4000 [guide FILTER | The criteria of the*] vacancies 2
                        1 x submit_rating claude-sonnet-5-9 default forced 8000 [guide RATING | The criteria of the*] vacancies 10
                        1 x save_brief claude-sonnet-5-9 default asked 4000 searches 3 [guide BRIEF*]
                        11 x save_translation claude-sonnet-5-9 default forced 6000 [guide TRANSLATION*]
                        1 x submit_rating claude-sonnet-5-9 default forced 8000 [guide RATING | The criteria of the*] vacancies 1
                        """));
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("choices")
    void run_choiceOfModels_sendsEachTaskToItsModel(
            String name, AiSettingsFixture chosen, List<String> ids, String expected) {
        catalog.offers(offered(ids));

        run(chosen);

        assertThat(recorder.requests()).isEqualTo(expected);
    }

    @Test
    void run_anotherChoiceForEachTask_sendsEachToItsOwn() {
        catalog.offers(offered(List.of(HAIKU_5_5, HAIKU_4_5, SONNET_5_5, OPUS_5_5)));

        run(AiSettingsFixture.differentPerTask().withLimits(50, "0"));

        assertThat(recorder.requests()).isEqualTo("""
                        1 x submit_filter claude-haiku-5-5 low forced 4000 [guide FILTER | The criteria of the*] vacancies 10
                        1 x submit_filter_check claude-haiku-5-5 high forced 4000 [guide FILTER_CHECK | The notes of the*] vacancies 1 claims 1
                        1 x submit_filter claude-haiku-5-5 low forced 4000 [guide FILTER | The criteria of the*] vacancies 2
                        1 x submit_rating claude-sonnet-5-5 high asked 8000 [guide RATING | The criteria of the*] vacancies 10
                        1 x save_brief claude-sonnet-5-5 low asked 4000 searches 3 [guide BRIEF*]
                        11 x save_translation claude-haiku-4-5-20251001 default forced 6000 [guide TRANSLATION*]
                        1 x submit_rating claude-sonnet-5-5 high asked 8000 [guide RATING | The criteria of the*] vacancies 1
                        """);
    }

    @Test
    void run_haikuByHandRatesAtMaximum_isAskedWithRoomToThink() {
        catalog.offers(offered(NEWEST));

        run(allOn().withTier(ModelTier.BALANCED)
                .withBriefs(false)
                .withTranslate(false)
                .withModel(AiTask.RATING, HAIKU_5_5, Effort.MAX));

        assertThat(recorder.requests())
                .contains("submit_rating claude-haiku-5-5 max asked 96000 [guide RATING | On the hard rules:");
    }

    @Test
    void run_briefsOff_sendsNoBrief() {
        catalog.offers(offered(NEWEST));

        run(allOn().withTier(ModelTier.BALANCED).withBriefs(false));

        assertThat(recorder.requests()).isEqualTo("""
                        1 x submit_filter claude-haiku-5-5 medium forced 4000 [guide FILTER | The criteria of the*] vacancies 10
                        1 x submit_filter_check claude-haiku-5-5 medium forced 4000 [guide FILTER_CHECK | The notes of the*] vacancies 1 claims 1
                        1 x submit_filter claude-haiku-5-5 medium forced 4000 [guide FILTER | The criteria of the*] vacancies 2
                        1 x submit_rating claude-sonnet-5-5 high asked 8000 [guide RATING | The criteria of the*] vacancies 10
                        11 x save_translation claude-haiku-5-5 medium forced 6000 [guide TRANSLATION*]
                        1 x submit_rating claude-sonnet-5-5 high asked 8000 [guide RATING | The criteria of the*] vacancies 1
                        """);
    }

    @Test
    void run_translationOff_sendsNoTranslation() {
        catalog.offers(offered(NEWEST));

        run(allOn().withTier(ModelTier.BALANCED).withTranslate(false));

        assertThat(recorder.requests()).isEqualTo("""
                        1 x submit_filter claude-haiku-5-5 medium forced 4000 [guide FILTER | The criteria of the*] vacancies 10
                        1 x submit_filter_check claude-haiku-5-5 medium forced 4000 [guide FILTER_CHECK | The notes of the*] vacancies 1 claims 1
                        1 x submit_filter claude-haiku-5-5 medium forced 4000 [guide FILTER | The criteria of the*] vacancies 2
                        1 x submit_rating claude-sonnet-5-5 high asked 8000 [guide RATING | The criteria of the*] vacancies 10
                        1 x save_brief claude-sonnet-5-5 high asked 4000 searches 3 [guide BRIEF*]
                        1 x submit_rating claude-sonnet-5-5 high asked 8000 [guide RATING | The criteria of the*] vacancies 1
                        """);
    }

    @Test
    void run_cvAdviceOff_sendsTheSame() {
        catalog.offers(offered(NEWEST));

        run(allOn().withTier(ModelTier.BALANCED).withCvAdvice(false));

        assertThat(recorder.requests()).isEqualTo("""
                        1 x submit_filter claude-haiku-5-5 medium forced 4000 [guide FILTER | The criteria of the*] vacancies 10
                        1 x submit_filter_check claude-haiku-5-5 medium forced 4000 [guide FILTER_CHECK | The notes of the*] vacancies 1 claims 1
                        1 x submit_filter claude-haiku-5-5 medium forced 4000 [guide FILTER | The criteria of the*] vacancies 2
                        1 x submit_rating claude-sonnet-5-5 high asked 8000 [guide RATING | The criteria of the*] vacancies 10
                        1 x save_brief claude-sonnet-5-5 high asked 4000 searches 3 [guide BRIEF*]
                        11 x save_translation claude-haiku-5-5 medium forced 6000 [guide TRANSLATION*]
                        1 x submit_rating claude-sonnet-5-5 high asked 8000 [guide RATING | The criteria of the*] vacancies 1
                        """);
    }

    @Test
    void run_largeModelSearchesNoWeb_sendsNoBrief() {
        catalog.offers(List.of(
                OfferedModelFixture.of(HAIKU_5_5, "Claude Haiku 5.5", "haiku").build(),
                OfferedModelFixture.of(SONNET_5_5, "Claude Sonnet 5.5", "sonnet")
                        .withWebSearch(false)
                        .build()));

        run(allOn().withTier(ModelTier.BALANCED));

        assertThat(recorder.requests()).isEqualTo("""
                        1 x submit_filter claude-haiku-5-5 medium forced 4000 [guide FILTER | The criteria of the*] vacancies 10
                        1 x submit_filter_check claude-haiku-5-5 medium forced 4000 [guide FILTER_CHECK | The notes of the*] vacancies 1 claims 1
                        1 x submit_filter claude-haiku-5-5 medium forced 4000 [guide FILTER | The criteria of the*] vacancies 2
                        1 x submit_rating claude-sonnet-5-5 high asked 8000 [guide RATING | The criteria of the*] vacancies 10
                        11 x save_translation claude-haiku-5-5 medium forced 6000 [guide TRANSLATION*]
                        1 x submit_rating claude-sonnet-5-5 high asked 8000 [guide RATING | The criteria of the*] vacancies 1
                        """);
    }

    @Test
    void run_moneyForFewVacancies_takesSmallerBatches() {
        catalog.offers(offered(NEWEST));

        run(allOn().withTier(ModelTier.QUALITY).withLimits(50, "0.03"));

        assertThat(recorder.requests()).isEqualTo("""
                        1 x submit_filter claude-sonnet-5-5 high asked 4000 [guide FILTER | The criteria of the*] vacancies 7
                        1 x submit_filter claude-sonnet-5-5 high asked 4000 [guide FILTER | The criteria of the*] vacancies 5
                        1 x submit_filter_check claude-sonnet-5-5 high asked 4000 [guide FILTER_CHECK | The notes of the*] vacancies 1 claims 1
                        """);
    }

    @Test
    void run_moneyForNoRating_stopsBeforeTheLargeModel() {
        catalog.offers(offered(NEWEST));

        run(allOn().withTier(ModelTier.QUALITY).withLimits(50, "0.46"));

        assertThat(recorder.requests()).isEqualTo("""
                        1 x submit_filter claude-sonnet-5-5 high asked 4000 [guide FILTER | The criteria of the*] vacancies 10
                        1 x submit_filter_check claude-sonnet-5-5 high asked 4000 [guide FILTER_CHECK | The notes of the*] vacancies 1 claims 1
                        1 x submit_filter claude-sonnet-5-5 high asked 4000 [guide FILTER | The criteria of the*] vacancies 2
                        """);
    }
}
