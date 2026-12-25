package io.github.akolpako.jobscrawler.application.model;

import static io.github.akolpako.jobscrawler.domain.fixture.ModelTableFixture.HAIKU;
import static io.github.akolpako.jobscrawler.domain.fixture.ModelTableFixture.OPUS;
import static io.github.akolpako.jobscrawler.domain.fixture.ModelTableFixture.SONNET;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.tuple;

import io.github.akolpako.jobscrawler.application.fake.FakeModelSettingsRepository;
import io.github.akolpako.jobscrawler.application.fake.FakeModelTables;
import io.github.akolpako.jobscrawler.application.fake.FakeProviderAccessRepository;
import io.github.akolpako.jobscrawler.application.port.in.model.ChoosableModel;
import io.github.akolpako.jobscrawler.application.port.in.model.ModelChoices;
import io.github.akolpako.jobscrawler.domain.fixture.ModelKeyFixture;
import io.github.akolpako.jobscrawler.domain.fixture.ModelTableFixture;
import io.github.akolpako.jobscrawler.domain.fixture.OfferedModelFixture;
import io.github.akolpako.jobscrawler.domain.model.KeyCheckOutcome;
import io.github.akolpako.jobscrawler.domain.model.ModelTier;
import io.github.akolpako.jobscrawler.domain.model.PreferenceTables;
import io.github.akolpako.jobscrawler.domain.model.ProviderKind;
import io.github.akolpako.jobscrawler.domain.model.RoleChoice;
import io.github.akolpako.jobscrawler.domain.model.TierChoice;
import java.time.Instant;
import java.util.Set;
import org.junit.jupiter.api.Test;

class ModelChoicesServiceTest {

    private static final Instant CHECKED = Instant.parse("2026-12-05T09:05:00Z");

    private final FakeProviderAccessRepository keys = new FakeProviderAccessRepository();
    private final ModelChoicesService service = new ModelChoicesService(
            new ModelSettingsService(
                    new FakeModelSettingsRepository(),
                    new PreferenceTables(Set.of(ProviderKind.ANTHROPIC)),
                    new FakeModelTables(ModelTableFixture.create().build())),
            keys,
            new FakeModelTables(ModelTableFixture.create().build()));

    @Test
    void choices_beforeCheck_givesFirstModelsWithAvailabilityUnknown() {
        keys.save(ModelKeyFixture.create().build());

        ModelChoices choices = service.choices();

        assertThat(choices.tiers())
                .contains(new TierChoice(
                        ModelTier.BALANCED, new RoleChoice(HAIKU, HAIKU), new RoleChoice(SONNET, SONNET)));
        assertThat(choices.models()).extracting(ChoosableModel::available).containsOnlyNulls();
    }

    @Test
    void choices_afterCheck_marksFallbackAndUnknownModels() {
        keys.save(ModelKeyFixture.create()
                .withCheck(CHECKED, KeyCheckOutcome.ACCEPTED)
                .withOffered(
                        CHECKED,
                        OfferedModelFixture.create(),
                        OfferedModelFixture.of(OPUS, "Claude Opus 5.5", "opus"),
                        OfferedModelFixture.of("claude-sonnet-5-7", "Claude Sonnet 5.7", "sonnet"))
                .build());

        ModelChoices choices = service.choices();

        assertThat(choices.tiers())
                .contains(
                        new TierChoice(ModelTier.BALANCED, new RoleChoice(HAIKU, HAIKU), new RoleChoice(OPUS, SONNET)));
        assertThat(choices.models())
                .extracting(ChoosableModel::id, ChoosableModel::available, ChoosableModel::known)
                .containsExactly(
                        tuple(HAIKU, true, true),
                        tuple(ModelTableFixture.HAIKU_OLD, false, true),
                        tuple(SONNET, false, true),
                        tuple(OPUS, true, true),
                        tuple("claude-sonnet-5-7", true, false));
    }

    @Test
    void choices_noKey_givesCheckedAtNull() {
        ModelChoices choices = service.choices();

        assertThat(choices.checkedAt()).isNull();
    }
}
