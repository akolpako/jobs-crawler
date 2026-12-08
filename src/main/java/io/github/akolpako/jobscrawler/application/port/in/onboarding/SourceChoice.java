package io.github.akolpako.jobscrawler.application.port.in.onboarding;

import java.util.Objects;

/** Whether one source collects; its limits stay as the server stored them. */
public record SourceChoice(String id, boolean enabled) {

    public SourceChoice {
        Objects.requireNonNull(id, "id");
    }
}
