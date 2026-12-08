package io.github.akolpako.jobscrawler.adapter.in.rest.onboarding;

import io.github.akolpako.jobscrawler.adapter.in.rest.shared.Requests;
import io.github.akolpako.jobscrawler.application.port.in.onboarding.SourceChoice;
import org.jspecify.annotations.Nullable;

/** Whether a source collects; its limits stay. */
record OnboardingSource(@Nullable String id, @Nullable Boolean enabled) {

    SourceChoice toChoice() {
        return new SourceChoice(Requests.required(id, "sources[].id"), Requests.required(enabled, "sources[].enabled"));
    }
}
