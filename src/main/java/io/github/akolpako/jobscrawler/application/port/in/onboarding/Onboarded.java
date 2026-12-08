package io.github.akolpako.jobscrawler.application.port.in.onboarding;

import io.github.akolpako.jobscrawler.domain.config.Settings;
import java.util.Objects;

/**
 * @param settings        the settings as stored
 * @param criteriaVersion the active version of the criteria
 */
public record Onboarded(Settings settings, int criteriaVersion) {

    public Onboarded {
        Objects.requireNonNull(settings, "settings");
    }
}
