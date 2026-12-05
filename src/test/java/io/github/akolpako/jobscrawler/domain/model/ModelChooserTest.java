package io.github.akolpako.jobscrawler.domain.model;

import static io.github.akolpako.jobscrawler.domain.fixture.ModelTableFixture.HAIKU;
import static io.github.akolpako.jobscrawler.domain.fixture.ModelTableFixture.HAIKU_OLD;
import static io.github.akolpako.jobscrawler.domain.fixture.ModelTableFixture.OPUS;
import static io.github.akolpako.jobscrawler.domain.fixture.ModelTableFixture.SONNET;
import static org.assertj.core.api.Assertions.assertThat;

import io.github.akolpako.jobscrawler.domain.fixture.ModelTableFixture;
import java.util.Set;
import org.junit.jupiter.api.Test;

class ModelChooserTest {

    private static final ModelTable TABLE = ModelTableFixture.create().build();
    private static final String NEW_SONNET = "claude-sonnet-5-7";

    @Test
    void choose_allAvailable_takesFirstOfEachList() {
        TierChoice choice = ModelChooser.choose(ModelTier.BALANCED, TABLE, Set.of(HAIKU, HAIKU_OLD, SONNET, OPUS));

        assertThat(choice)
                .isEqualTo(new TierChoice(
                        ModelTier.BALANCED, new RoleChoice(HAIKU, HAIKU), new RoleChoice(SONNET, SONNET)));
    }

    @Test
    void choose_firstMissing_takesNextAsFallback() {
        TierChoice choice = ModelChooser.choose(ModelTier.BALANCED, TABLE, Set.of(HAIKU_OLD, OPUS));

        assertThat(choice)
                .isEqualTo(new TierChoice(
                        ModelTier.BALANCED, new RoleChoice(HAIKU_OLD, HAIKU), new RoleChoice(OPUS, SONNET)));
    }

    @Test
    void choose_onlyModelOutsideTable_choosesNothing() {
        TierChoice choice = ModelChooser.choose(ModelTier.QUALITY, TABLE, Set.of(NEW_SONNET));

        assertThat(choice).isEqualTo(new TierChoice(ModelTier.QUALITY, null, null));
    }

    @Test
    void choose_noneAvailable_isIncomplete() {
        TierChoice choice = ModelChooser.choose(ModelTier.ECONOMY, TABLE, Set.of());

        assertThat(choice.complete()).isFalse();
    }

    @Test
    void choose_onlyOneRoleAvailable_leavesOtherEmpty() {
        TierChoice choice = ModelChooser.choose(ModelTier.BALANCED, TABLE, Set.of(HAIKU));

        assertThat(choice).isEqualTo(new TierChoice(ModelTier.BALANCED, new RoleChoice(HAIKU, HAIKU), null));
    }

    @Test
    void choose_tableWithoutTiers_choosesNothing() {
        TierChoice choice = ModelChooser.choose(
                ModelTier.BALANCED, ModelTableFixture.create().withoutTiers().build(), Set.of(HAIKU, SONNET));

        assertThat(choice).isEqualTo(new TierChoice(ModelTier.BALANCED, null, null));
    }
}
