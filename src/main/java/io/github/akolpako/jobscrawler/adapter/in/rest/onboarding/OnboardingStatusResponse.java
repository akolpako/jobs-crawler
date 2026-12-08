package io.github.akolpako.jobscrawler.adapter.in.rest.onboarding;

import io.github.akolpako.jobscrawler.application.port.in.onboarding.OnboardingStatus;

/**
 * @param needed    whether the database has no settings yet, so the UI shows the onboarding
 * @param vacancies vacancies the database holds already; they stay
 */
record OnboardingStatusResponse(boolean needed, long vacancies) {

    static OnboardingStatusResponse from(OnboardingStatus status) {
        return new OnboardingStatusResponse(status.needed(), status.vacancies());
    }
}
