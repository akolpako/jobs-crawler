package io.github.akolpako.jobscrawler.adapter.in.rest.onboarding;

import io.github.akolpako.jobscrawler.adapter.in.rest.config.SettingsBody;
import io.github.akolpako.jobscrawler.application.port.in.onboarding.Onboarded;

/**
 * @param settings        the settings as stored
 * @param criteriaVersion the active version of the criteria
 */
record OnboardedResponse(SettingsBody settings, int criteriaVersion) {

    static OnboardedResponse from(Onboarded onboarded, boolean scheduleRuns) {
        return new OnboardedResponse(
                SettingsBody.from(onboarded.settings(), scheduleRuns), onboarded.criteriaVersion());
    }
}
