package io.github.akolpako.jobscrawler.application.model;

import static io.github.akolpako.jobscrawler.domain.fixture.ModelTableFixture.HAIKU;
import static io.github.akolpako.jobscrawler.domain.fixture.ModelTableFixture.HAIKU_OLD;
import static io.github.akolpako.jobscrawler.domain.fixture.ModelTableFixture.OPUS;
import static io.github.akolpako.jobscrawler.domain.fixture.ModelTableFixture.SONNET;
import static org.assertj.core.api.Assertions.assertThat;

import io.github.akolpako.jobscrawler.application.fake.FakeAgentActivity;
import io.github.akolpako.jobscrawler.application.fake.FakeEvaluationModel;
import io.github.akolpako.jobscrawler.application.fake.FakeModelKeyRepository;
import io.github.akolpako.jobscrawler.application.fake.FakeModelTables;
import io.github.akolpako.jobscrawler.application.port.in.model.KeySummary;
import io.github.akolpako.jobscrawler.application.port.in.model.ModelOption;
import io.github.akolpako.jobscrawler.application.port.in.model.PresetOption;
import io.github.akolpako.jobscrawler.application.port.in.model.ProviderOption;
import io.github.akolpako.jobscrawler.domain.fixture.ModelKeyFixture;
import io.github.akolpako.jobscrawler.domain.fixture.ModelTableFixture;
import io.github.akolpako.jobscrawler.domain.fixture.OfferedModelFixture;
import io.github.akolpako.jobscrawler.domain.model.AiTask;
import io.github.akolpako.jobscrawler.domain.model.Effort;
import io.github.akolpako.jobscrawler.domain.model.ModelTier;
import io.github.akolpako.jobscrawler.domain.model.RoleChoice;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

class ModelOptionsServiceTest {

    private static final Instant CHECKED = Instant.parse("2026-12-05T10:00:00Z");
    private static final List<Effort> ALL_LEVELS =
            List.of(Effort.LOW, Effort.MEDIUM, Effort.HIGH, Effort.XHIGH, Effort.MAX);
    private static final Map<AiTask, BigDecimal> COSTS_OF_SONNET = Map.of(
            AiTask.HARD_RULES,
            new BigDecimal("0.4000"),
            AiTask.TRANSLATION,
            new BigDecimal("0.7600"),
            AiTask.RATING,
            new BigDecimal("0.2400"),
            AiTask.COMPANY_BRIEFS,
            new BigDecimal("1.6800"));

    private final FakeModelKeyRepository keys = new FakeModelKeyRepository();
    private final FakeAgentActivity activity = new FakeAgentActivity();
    private final ModelOptionsService service = new ModelOptionsService(
            keys, new FakeModelTables(ModelTableFixture.create().build()), new FakeEvaluationModel(), activity);

    @Test
    void options_noAgentCalledYet_haveNoLastCall() {
        assertThat(service.options().lastAgentCall()).isNull();
    }

    @Test
    void options_agentCalled_giveTheTimeOfItsLastCall() {
        activity.used(CHECKED);

        assertThat(service.options().lastAgentCall()).isEqualTo(CHECKED);
    }

    @Test
    void options_noKey_offerTheModelsOfTheTable() {
        ProviderOption provider = service.options().providers().getFirst();

        assertThat(provider.key()).isNull();
        assertThat(provider.webSearch()).isTrue();
        assertThat(provider.models())
                .extracting(ModelOption::id)
                .containsExactlyInAnyOrder(HAIKU, HAIKU_OLD, SONNET, OPUS);
    }

    @Test
    void options_acceptedKey_offerWhatItsCheckListed() {
        keys.save(ModelKeyFixture.create()
                .withOffered(
                        CHECKED,
                        OfferedModelFixture.of(SONNET, "Sonnet of the key", "sonnet"),
                        OfferedModelFixture.of("claude-sonnet-5-9", "Claude Sonnet 5.9", "sonnet")
                                .withWebSearch(null)
                                .withEfforts(Effort.LOW, Effort.HIGH))
                .build());

        ProviderOption provider = service.options().providers().getFirst();

        assertThat(provider.key())
                .isEqualTo(KeySummary.of(ModelKeyFixture.create().build()));
        assertThat(provider.models())
                .containsExactly(
                        new ModelOption(
                                SONNET, "Sonnet of the key", ALL_LEVELS, Effort.HIGH, true, true, COSTS_OF_SONNET),
                        new ModelOption(
                                "claude-sonnet-5-9",
                                "Claude Sonnet 5.9",
                                List.of(Effort.LOW, Effort.HIGH),
                                null,
                                null,
                                false,
                                Map.of()));
    }

    @Test
    void options_noKey_presetsGiveTheirFirstModels() {
        List<PresetOption> presets = service.options().presets();

        assertThat(presets)
                .extracting(PresetOption::tier)
                .containsExactly(ModelTier.ECONOMY, ModelTier.BALANCED, ModelTier.QUALITY);
        assertThat(presets.get(1).models())
                .hasSize(8)
                .containsEntry(AiTask.HARD_RULES, new RoleChoice(HAIKU, HAIKU))
                .containsEntry(AiTask.RATING, new RoleChoice(SONNET, SONNET))
                .containsEntry(AiTask.CV_FIT, new RoleChoice(OPUS, OPUS));
    }

    @Test
    void options_keyWithoutTheFirstModel_presetsNameTheOneInstead() {
        keys.save(ModelKeyFixture.create()
                .withOffered(CHECKED, OfferedModelFixture.of(OPUS, "Claude Opus 5.5", "opus"))
                .build());

        PresetOption balanced = service.options().presets().get(1);

        assertThat(balanced.models())
                .doesNotContainKey(AiTask.HARD_RULES)
                .containsEntry(AiTask.RATING, new RoleChoice(OPUS, SONNET));
    }

    @Test
    void options_table_tellTheDateOfItsPrices() {
        assertThat(service.options().pricesAsOf()).isEqualTo(LocalDate.parse("2026-12-05"));
    }
}
