package io.github.akolpako.jobscrawler.adapter.out.onboarding;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import io.github.akolpako.jobscrawler.domain.fixture.CountryPresetFixture;
import io.github.akolpako.jobscrawler.domain.onboarding.CountryPreset;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import tools.jackson.databind.json.JsonMapper;

class CountryPresetResourcesTest {

    private final JsonMapper json = JsonMapper.builder().build();

    @Test
    void all_presetsOfTheBuild_byCode() {
        List<CountryPreset> presets = new CountryPresetResources(json).all();

        assertThat(presets)
                .containsExactly(
                        CountryPresetFixture.ch().build(),
                        CountryPresetFixture.es().build(),
                        CountryPresetFixture.ru().build());
    }

    @ParameterizedTest
    @CsvSource({
        "not-iso, XX.json, Not an ISO 3166 country code: XX",
        "first-fail, AT.json, firstFail must be levelFailWords",
        "repeated, AT.json, passWords repeats Entwickler",
        "unknown-field, AT.json, sites",
        "missing-field, AT.json, zone",
        "other-code, AT.json, has the code CH"
    })
    void read_brokenFile_namesTheFileAndTheFault(String broken, String file, String fault) {
        String pattern = "classpath:countries-broken/" + broken + "/*.json";

        assertThatThrownBy(() -> CountryPresetResources.read(json, pattern))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining(file)
                .hasMessageContaining(fault);
    }
}
