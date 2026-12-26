package io.github.akolpako.jobscrawler.application.model;

import static io.github.akolpako.jobscrawler.domain.fixture.ModelTableFixture.HAIKU;
import static io.github.akolpako.jobscrawler.domain.fixture.ModelTableFixture.HAIKU_OLD;
import static io.github.akolpako.jobscrawler.domain.fixture.ModelTableFixture.OPUS;
import static io.github.akolpako.jobscrawler.domain.fixture.ModelTableFixture.SONNET;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.tuple;

import io.github.akolpako.jobscrawler.application.fake.FakeAgentActivity;
import io.github.akolpako.jobscrawler.application.fake.FakeEvaluationModel;
import io.github.akolpako.jobscrawler.application.fake.FakeModelTables;
import io.github.akolpako.jobscrawler.application.fake.FakeProviderAccessRepository;
import io.github.akolpako.jobscrawler.application.fake.ForwardingProviderAccessRepository;
import io.github.akolpako.jobscrawler.application.port.in.model.CostUnit;
import io.github.akolpako.jobscrawler.application.port.in.model.KeySummary;
import io.github.akolpako.jobscrawler.application.port.in.model.ModelOption;
import io.github.akolpako.jobscrawler.application.port.in.model.PresetOption;
import io.github.akolpako.jobscrawler.application.port.in.model.Pricing;
import io.github.akolpako.jobscrawler.application.port.in.model.ProviderOption;
import io.github.akolpako.jobscrawler.application.port.in.model.ProviderState;
import io.github.akolpako.jobscrawler.application.port.in.model.TaskOption;
import io.github.akolpako.jobscrawler.application.port.out.model.ProviderAccessRepository;
import io.github.akolpako.jobscrawler.domain.fixture.ModelKeyFixture;
import io.github.akolpako.jobscrawler.domain.fixture.ModelTableFixture;
import io.github.akolpako.jobscrawler.domain.fixture.OfferedModelFixture;
import io.github.akolpako.jobscrawler.domain.model.AiTask;
import io.github.akolpako.jobscrawler.domain.model.Effort;
import io.github.akolpako.jobscrawler.domain.model.KeyCheckOutcome;
import io.github.akolpako.jobscrawler.domain.model.ModelTier;
import io.github.akolpako.jobscrawler.domain.model.ProviderKind;
import io.github.akolpako.jobscrawler.domain.model.RoleChoice;
import io.github.akolpako.jobscrawler.domain.model.UnreadableKey;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

class ModelOptionsServiceTest {

    private static final Instant CHECKED = Instant.parse("2026-12-05T10:00:00Z");
    private static final Instant LATER = Instant.parse("2026-12-06T10:00:00Z");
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
            new BigDecimal("1.6800"),
            AiTask.CV_REVIEW,
            new BigDecimal("0.0900"),
            AiTask.CV_FIT,
            new BigDecimal("0.0900"));

    private final FakeProviderAccessRepository keys = new FakeProviderAccessRepository();
    private final FakeAgentActivity activity = new FakeAgentActivity();
    private final ModelOptionsService service = serviceOf(keys);

    private ModelOptionsService serviceOf(ProviderAccessRepository keysOf) {
        return new ModelOptionsService(
                keysOf, new FakeModelTables(ModelTableFixture.create().build()), new FakeEvaluationModel(), activity);
    }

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
                                SONNET,
                                "Sonnet of the key",
                                ALL_LEVELS,
                                Effort.HIGH,
                                true,
                                Pricing.KNOWN,
                                COSTS_OF_SONNET),
                        new ModelOption(
                                "claude-sonnet-5-9",
                                "Claude Sonnet 5.9",
                                List.of(Effort.LOW, Effort.HIGH),
                                null,
                                null,
                                Pricing.UNKNOWN,
                                Map.of()));
    }

    @Test
    void options_keyThatListsOneModel_stillNameEveryModelOfTheTable() {
        keys.save(ModelKeyFixture.create()
                .withOffered(CHECKED, OfferedModelFixture.of(SONNET, "Sonnet of the key", "sonnet"))
                .build());

        assertThat(service.options().providers().getFirst().names())
                .containsEntry(OPUS, "Claude Opus 5.5")
                .containsKeys(HAIKU, HAIKU_OLD, SONNET);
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

    @Test
    void options_tasks_sayWhatTheirCostsAreFor() {
        assertThat(service.options().tasks())
                .containsExactly(
                        new TaskOption(AiTask.CARD_CHECK, CostUnit.SOURCE_RUN, new BigDecimal("0.05")),
                        new TaskOption(AiTask.HARD_RULES, CostUnit.TYPICAL_RUN, null),
                        new TaskOption(AiTask.REJECTION_CHECK, null, null),
                        new TaskOption(AiTask.COMPANY_BRIEFS, CostUnit.TYPICAL_RUN, null),
                        new TaskOption(AiTask.RATING, CostUnit.TYPICAL_RUN, null),
                        new TaskOption(AiTask.TRANSLATION, CostUnit.TYPICAL_RUN, null),
                        new TaskOption(AiTask.CV_REVIEW, CostUnit.CALL, null),
                        new TaskOption(AiTask.CV_FIT, CostUnit.CALL, null));
    }

    @Test
    void options_table_tellTheVacanciesOfATypicalRun() {
        assertThat(service.options().typicalVacancies()).isEqualTo(100);
    }

    @Nested
    class OpenAi {

        private final ModelOptionsService overBoth = new ModelOptionsService(
                keys,
                new FakeModelTables(ModelTableFixture.create().build(), ModelTableFixture.openAi()),
                new FakeEvaluationModel(),
                activity);

        @Test
        void options_openAiKey_giveEffortsPricesAndEstimates() {
            keys.save(ModelKeyFixture.create()
                    .withProvider(ProviderKind.OPENAI)
                    .withOffered(
                            CHECKED,
                            OfferedModelFixture.of(ModelTableFixture.TERRA, ModelTableFixture.TERRA, "gpt"),
                            OfferedModelFixture.of("gpt-7", "gpt-7", "gpt"))
                    .build());

            ProviderOption provider = providerOf(ProviderKind.OPENAI);

            assertThat(provider.models())
                    .extracting(ModelOption::id, ModelOption::name, ModelOption::defaultEffort, ModelOption::pricing)
                    .containsExactly(
                            tuple(ModelTableFixture.TERRA, "GPT-6.1 Terra", Effort.MEDIUM, Pricing.KNOWN),
                            tuple("gpt-7", "gpt-7", null, Pricing.UNKNOWN));
            assertThat(provider.models().getFirst().efforts()).isEqualTo(ALL_LEVELS);
            assertThat(provider.models().getFirst().costs())
                    .containsEntry(AiTask.RATING, new BigDecimal("0.1200"))
                    .containsEntry(AiTask.COMPANY_BRIEFS, new BigDecimal("1.2000"));
        }

        private ProviderOption providerOf(ProviderKind kind) {
            return overBoth.options().providers().stream()
                    .filter(option -> option.provider() == kind)
                    .findFirst()
                    .orElseThrow();
        }
    }

    @Nested
    class State {

        @Test
        void noKey_isMissing() {
            assertThat(stateOf(service)).isEqualTo(ProviderState.MISSING);
        }

        @Test
        void keyNeverChecked_isUnchecked() {
            keys.save(ModelKeyFixture.create().build());

            assertThat(stateOf(service)).isEqualTo(ProviderState.UNCHECKED);
        }

        @Test
        void providerOutOfReachWhenSaved_isUnchecked() {
            keys.save(ModelKeyFixture.create()
                    .withCheck(CHECKED, KeyCheckOutcome.UNREACHABLE)
                    .build());

            assertThat(stateOf(service)).isEqualTo(ProviderState.UNCHECKED);
        }

        @Test
        void providerOutOfReachAfterAnAcceptedCheck_isStillAccepted() {
            keys.save(ModelKeyFixture.create()
                    .withCheck(LATER, KeyCheckOutcome.UNREACHABLE)
                    .withOffered(CHECKED, OfferedModelFixture.create())
                    .build());

            ProviderOption provider = service.options().providers().getFirst();

            assertThat(provider.state()).isEqualTo(ProviderState.ACCEPTED);
            assertThat(provider.modelsAsOf()).isEqualTo(CHECKED);
        }

        @Test
        void refusedAfterAnAcceptedCheck_isRejected() {
            keys.save(ModelKeyFixture.create()
                    .withCheck(LATER, KeyCheckOutcome.REJECTED)
                    .withOffered(CHECKED, OfferedModelFixture.create())
                    .build());

            assertThat(stateOf(service)).isEqualTo(ProviderState.REJECTED);
        }

        @Test
        void masterKeyLost_isUnreadableWithItsHint() {
            ProviderOption provider =
                    serviceOf(new MasterKeyLost(keys)).options().providers().getFirst();

            assertThat(provider.state()).isEqualTo(ProviderState.UNREADABLE);
            assertThat(provider.key())
                    .isEqualTo(new KeySummary(ProviderKind.ANTHROPIC, "AbCd", ModelKeyFixture.SAVED_AT, null));
        }

        private static ProviderState stateOf(ModelOptionsService options) {
            return options.options().providers().getFirst().state();
        }
    }

    private static final class MasterKeyLost extends ForwardingProviderAccessRepository {

        MasterKeyLost(ProviderAccessRepository delegate) {
            super(delegate);
        }

        @Override
        public Optional<UnreadableKey> findUnreadable(ProviderKind provider) {
            return Optional.of(new UnreadableKey(provider, "AbCd", ModelKeyFixture.SAVED_AT));
        }
    }
}
