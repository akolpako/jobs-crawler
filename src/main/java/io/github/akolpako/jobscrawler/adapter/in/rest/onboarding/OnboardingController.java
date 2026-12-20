package io.github.akolpako.jobscrawler.adapter.in.rest.onboarding;

import io.github.akolpako.jobscrawler.adapter.in.scheduler.ServerSchedule;
import io.github.akolpako.jobscrawler.application.port.in.onboarding.OnboardUseCase;
import java.util.List;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** The first configuration of a database, shown while it has no settings. */
@RestController
@RequestMapping("/api/onboarding")
class OnboardingController {

    private final OnboardUseCase onboard;
    private final ServerSchedule serverSchedule;

    OnboardingController(OnboardUseCase onboard, ServerSchedule serverSchedule) {
        this.onboard = onboard;
        this.serverSchedule = serverSchedule;
    }

    @GetMapping
    OnboardingStatusResponse status() {
        return OnboardingStatusResponse.from(onboard.status());
    }

    /** The countries to choose from, by code; answered before the database has settings. */
    @GetMapping("/countries")
    List<OnboardingCountryResponse> countries() {
        return onboard.countries().stream().map(OnboardingCountryResponse::from).toList();
    }

    /**
     * Writes the whole configuration; 400 with the {@code part} to correct, 409 when the database has settings
     * already, for example written from another tab.
     */
    @PostMapping
    OnboardedResponse onboard(@RequestBody OnboardingRequest body) {
        return OnboardedResponse.from(onboard.onboard(body.toCommand()), serverSchedule.runs());
    }
}
