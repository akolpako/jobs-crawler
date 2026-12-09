package io.github.akolpako.jobscrawler.adapter.in.rest.onboarding;

import io.github.akolpako.jobscrawler.domain.onboarding.CountryPreset;
import java.util.List;

/** A country the onboarding offers, with what its pages suggest in it; what only the server writes stays out. */
record OnboardingCountryResponse(
        String code,
        String zone,
        String currency,
        List<String> languages,
        List<String> searchWords,
        List<String> passWords,
        List<String> levelFailWords,
        List<String> firstFail) {

    static OnboardingCountryResponse from(CountryPreset preset) {
        return new OnboardingCountryResponse(
                preset.code(),
                preset.zone(),
                preset.currency(),
                preset.languages(),
                preset.searchWords(),
                preset.passWords(),
                preset.levelFailWords(),
                preset.firstFail());
    }
}
