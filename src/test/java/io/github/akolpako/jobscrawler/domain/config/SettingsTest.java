package io.github.akolpako.jobscrawler.domain.config;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import io.github.akolpako.jobscrawler.domain.company.CompanyNames;
import io.github.akolpako.jobscrawler.domain.fixture.SettingsFixture;
import io.github.akolpako.jobscrawler.domain.shared.InvalidValueException;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class SettingsTest {

    @ParameterizedTest
    @ValueSource(ints = {0, -1})
    void new_reevaluateDaysBelowOne_isRejected(int days) {
        SettingsFixture settings = SettingsFixture.create().withReevaluateDays(days);

        assertThatThrownBy(settings::build)
                .isInstanceOf(InvalidValueException.class)
                .hasMessage("reevaluateDays must be at least 1");
    }

    @ParameterizedTest
    @ValueSource(doubles = {0, -0.1, 1.01})
    void new_dedupThresholdOutOfRange_isRejected(double threshold) {
        SettingsFixture settings = SettingsFixture.create().withDedupThreshold(threshold);

        assertThatThrownBy(settings::build)
                .isInstanceOf(InvalidValueException.class)
                .hasMessage("dedupThreshold must be above 0 and at most 1");
    }

    @Test
    void new_suffixWithoutLetters_isRejected() {
        SettingsFixture settings = SettingsFixture.create().withCompanySuffixes("AG", "()");

        assertThatThrownBy(settings::build)
                .isInstanceOf(InvalidValueException.class)
                .hasMessage("Invalid company suffix: '()'");
    }

    @Test
    void companyNames_givenSuffixes_dropsThem() {
        Settings settings =
                SettingsFixture.create().withCompanySuffixes("AG", "(Schweiz)").build();

        CompanyNames names = settings.companyNames();

        assertThat(names.normalize("Talwerk (Schweiz) AG")).isEqualTo("talwerk");
    }

    @Test
    void companyNames_suffixNotListed_keepsIt() {
        Settings settings = SettingsFixture.create().withCompanySuffixes("AG").build();

        CompanyNames names = settings.companyNames();

        assertThat(names.normalize("Example GmbH")).isEqualTo("example gmbh");
    }
}
