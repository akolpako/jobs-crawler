package io.github.akolpako.jobscrawler.domain.model;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import io.github.akolpako.jobscrawler.domain.fixture.ModelSettingsFixture;
import io.github.akolpako.jobscrawler.domain.shared.InvalidValueException;
import java.util.Set;
import org.junit.jupiter.api.Test;

class PreferenceTablesTest {

    private static final PreferenceTables NO_TABLES = new PreferenceTables(Set.of());
    private static final PreferenceTables ANTHROPIC = new PreferenceTables(Set.of(ProviderKind.ANTHROPIC));

    @Test
    void check_autoWithoutTableOfProvider_isRefused() {
        ModelSettings auto =
                ModelSettingsFixture.create().withTier(ModelTier.BALANCED).build();

        assertThatThrownBy(() -> NO_TABLES.check(auto))
                .isInstanceOf(InvalidValueException.class)
                .hasMessage(
                        "The server cannot choose the models of provider anthropic itself: set mode manual and name both models");
    }

    @Test
    void check_manualWithoutTableOfProvider_isKept() {
        ModelSettings manual = ModelSettingsFixture.create()
                .withModels("claude-haiku-5-5", "claude-opus-5-5")
                .build();

        assertThat(NO_TABLES.check(manual)).isEqualTo(manual);
    }

    @Test
    void check_autoWithTableOfProvider_isKept() {
        ModelSettings auto =
                ModelSettingsFixture.create().withTier(ModelTier.ECONOMY).build();

        assertThat(ANTHROPIC.check(auto)).isEqualTo(auto);
    }
}
