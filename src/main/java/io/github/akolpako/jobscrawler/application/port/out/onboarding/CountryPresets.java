package io.github.akolpako.jobscrawler.application.port.out.onboarding;

import io.github.akolpako.jobscrawler.domain.onboarding.CountryPreset;
import java.util.List;

/** The countries the onboarding offers: one preset per country that has one. */
public interface CountryPresets {

    /** Ordered by code. */
    List<CountryPreset> all();
}
