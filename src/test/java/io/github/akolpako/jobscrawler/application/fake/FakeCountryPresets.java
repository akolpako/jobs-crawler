package io.github.akolpako.jobscrawler.application.fake;

import io.github.akolpako.jobscrawler.application.port.out.onboarding.CountryPresets;
import io.github.akolpako.jobscrawler.domain.onboarding.CountryPreset;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;

/** The presets it is built with, by code. */
public final class FakeCountryPresets implements CountryPresets {

    private final List<CountryPreset> presets;

    public FakeCountryPresets(CountryPreset... presets) {
        this.presets = Arrays.stream(presets)
                .sorted(Comparator.comparing(CountryPreset::code))
                .toList();
    }

    @Override
    public List<CountryPreset> all() {
        return presets;
    }
}
