package io.github.akolpako.jobscrawler.adapter.in.mcp.tracker;

import com.fasterxml.jackson.annotation.JsonUnwrapped;
import io.github.akolpako.jobscrawler.application.port.in.tracker.Registration;
import java.time.LocalDate;

/**
 * @param alreadyRegistered {@code true} when the application was stored already and is returned unchanged
 */
record RegistrationView(@JsonUnwrapped ApplicationView application, boolean alreadyRegistered) {

    static RegistrationView from(Registration registration, LocalDate today) {
        return new RegistrationView(ApplicationView.from(registration.application(), today), registration.existing());
    }
}
