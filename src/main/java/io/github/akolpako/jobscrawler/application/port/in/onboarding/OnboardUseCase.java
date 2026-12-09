package io.github.akolpako.jobscrawler.application.port.in.onboarding;

import io.github.akolpako.jobscrawler.application.port.out.shared.ConcurrentUpdateException;
import io.github.akolpako.jobscrawler.domain.onboarding.CountryPreset;
import io.github.akolpako.jobscrawler.domain.shared.IllegalTransitionException;
import io.github.akolpako.jobscrawler.domain.shared.InvalidValueException;
import java.util.List;

/**
 * The first configuration of a database, written in one call at the end of the onboarding. A database is configured
 * once it has settings; the settings are written last, so a call broken off earlier leaves the database to be
 * onboarded again, and the repeated call writes the same parts once more without adding to them.
 */
public interface OnboardUseCase {

    OnboardingStatus status();

    /** The countries the onboarding offers, by code. */
    List<CountryPreset> countries();

    /**
     * Checks every part, then writes the country, the sources, the criteria and the settings, in that order.
     *
     * @throws IllegalTransitionException when the database has settings already
     * @throws InvalidValueException      when a part is wrong, naming the part; nothing is written then
     * @throws ConcurrentUpdateException  when another call stores the settings first
     */
    Onboarded onboard(Onboarding onboarding);
}
