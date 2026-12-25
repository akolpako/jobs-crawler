package io.github.akolpako.jobscrawler.application.collect;

import static org.assertj.core.api.Assertions.assertThat;

import io.github.akolpako.jobscrawler.adapter.out.model.RequestRecorder;
import io.github.akolpako.jobscrawler.application.fake.FakeModelTables;
import io.github.akolpako.jobscrawler.application.port.in.collect.CollectCommand;
import io.github.akolpako.jobscrawler.domain.fixture.AiSettingsFixture;
import io.github.akolpako.jobscrawler.domain.fixture.CriteriaFixture;
import io.github.akolpako.jobscrawler.domain.fixture.ModelKeyFixture;
import io.github.akolpako.jobscrawler.domain.fixture.OfferedModelFixture;
import io.github.akolpako.jobscrawler.domain.fixture.SourceConfigFixture;
import io.github.akolpako.jobscrawler.domain.model.ModelTier;
import java.util.List;
import java.util.stream.Stream;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;

class CardCheckRequestsTest extends CollectHarness {

    private static final String HAIKU_5_5 = "claude-haiku-5-5";
    private static final String HAIKU_4_5 = "claude-haiku-4-5-20251001";
    private static final String SONNET_5_5 = "claude-sonnet-5-5";
    private static final String SONNET_5 = "claude-sonnet-5";
    private static final String OPUS_5_5 = "claude-opus-5-5";
    private static final String NOT_IN_TABLE = "claude-sonnet-5-9";
    private static final List<String> NEWEST = List.of(HAIKU_5_5, SONNET_5_5, OPUS_5_5);
    private static final List<String> OLDER = List.of(HAIKU_4_5, SONNET_5);

    private final RequestRecorder recorder = new RequestRecorder();

    @BeforeEach
    void cardsKeyAndCriteria() {
        modelInUse = recorder.evaluation();
        tablesInUse = new FakeModelTables(RequestRecorder.shippedTable());
        sourceConfigs.replace(
                SourceConfigFixture.create().withId("jobsch").withCardCheck().build());
        criteria.insert(CriteriaFixture.create().firstVersion(NOW));
        keys.save(ModelKeyFixture.create().build());
        twoEngineersAndAJunior();
    }

    private void collect(AiSettingsFixture chosen, List<String> ids) {
        modelSettings.save(chosen.build());
        catalog.offers(ids.stream()
                .map(id -> OfferedModelFixture.of(id, id, id.split("-")[1]).build())
                .toList());
        service().start(CollectCommand.ALL);
    }

    static Stream<Arguments> choices() {
        return Stream.of(
                Arguments.of("economy", AiSettingsFixture.create().withTier(ModelTier.ECONOMY), NEWEST, """
                        1 x submit_card_check claude-haiku-5-5 medium forced 8000 [guide CARD_CHECK | The criteria of the*] cards 2
                        """),
                Arguments.of("balanced", AiSettingsFixture.create().withTier(ModelTier.BALANCED), NEWEST, """
                        1 x submit_card_check claude-haiku-5-5 medium forced 8000 [guide CARD_CHECK | The criteria of the*] cards 2
                        """),
                Arguments.of("quality", AiSettingsFixture.create().withTier(ModelTier.QUALITY), NEWEST, """
                        1 x submit_card_check claude-sonnet-5-5 high asked 8000 [guide CARD_CHECK | The criteria of the*] cards 2
                        """),
                Arguments.of("balanced, older", AiSettingsFixture.create().withTier(ModelTier.BALANCED), OLDER, """
                        1 x submit_card_check claude-haiku-4-5-20251001 default forced 8000 [guide CARD_CHECK | The criteria of the*] cards 2
                        """),
                Arguments.of("quality, older", AiSettingsFixture.create().withTier(ModelTier.QUALITY), OLDER, """
                        1 x submit_card_check claude-sonnet-5 high forced 8000 [guide CARD_CHECK | The criteria of the*] cards 2
                        """),
                Arguments.of("by hand", AiSettingsFixture.create().withModels(SONNET_5, OPUS_5_5), OLDER, """
                        1 x submit_card_check claude-sonnet-5 high forced 8000 [guide CARD_CHECK | The criteria of the*] cards 2
                        """),
                Arguments.of(
                        "by hand, not in the table",
                        AiSettingsFixture.create().withModels(NOT_IN_TABLE, OPUS_5_5),
                        List.of(NOT_IN_TABLE, OPUS_5_5),
                        """
                        1 x submit_card_check claude-sonnet-5-9 default forced 8000 [guide CARD_CHECK | The criteria of the*] cards 2
                        """));
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("choices")
    void start_choiceOfModels_sendsCardsToTheSmallOne(
            String name, AiSettingsFixture chosen, List<String> ids, String expected) {
        collect(chosen, ids);

        assertThat(recorder.requests()).isEqualTo(expected);
    }

    @Test
    void start_anotherChoiceForEachTask_sendsCardsToTheirOwn() {
        collect(AiSettingsFixture.differentPerTask(), NEWEST);

        assertThat(recorder.requests()).isEqualTo("""
                        1 x submit_card_check claude-haiku-5-5 medium forced 8000 [guide CARD_CHECK | The criteria of the*] cards 2
                        """);
    }

    @Test
    void start_switchesOfTheOtherTasksOff_sendsCardsStill() {
        collect(
                AiSettingsFixture.create()
                        .withTier(ModelTier.BALANCED)
                        .withBriefs(false)
                        .withTranslate(false)
                        .withCvAdvice(false),
                NEWEST);

        assertThat(recorder.requests()).isEqualTo("""
                        1 x submit_card_check claude-haiku-5-5 medium forced 8000 [guide CARD_CHECK | The criteria of the*] cards 2
                        """);
    }

    @Test
    void start_cardCheckOfTheSourceOff_sendsNothing() {
        sourceConfigs.replace(SourceConfigFixture.create().withId("jobsch").build());

        collect(AiSettingsFixture.create().withTier(ModelTier.BALANCED), NEWEST);

        assertThat(recorder.requests()).isEmpty();
    }
}
