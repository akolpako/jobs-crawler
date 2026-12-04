package io.github.akolpako.jobscrawler.adapter.in.rest.config;

import io.github.akolpako.jobscrawler.adapter.in.rest.shared.NotFoundException;
import io.github.akolpako.jobscrawler.application.port.in.config.ConfigureUseCase;
import io.github.akolpako.jobscrawler.domain.config.Settings;
import io.github.akolpako.jobscrawler.domain.duplicate.DuplicateWords;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** Settings as a whole, the schedule included. */
@RestController
@RequestMapping("/api/settings")
class SettingsController {

    private final ConfigureUseCase configure;

    SettingsController(ConfigureUseCase configure) {
        this.configure = configure;
    }

    /** 404 until a preset or an archive configures the database. */
    @GetMapping
    SettingsBody get() {
        return configure
                .settings()
                .map(SettingsBody::from)
                .orElseThrow(() -> new NotFoundException("Settings are not configured yet"));
    }

    /**
     * Replaces the settings stored with the {@code version} of the body and answers them with the new version; 409
     * when someone saved in between. A list of words of the duplicates the body omits keeps its stored value: the
     * save checks the version, so the words read here belong to the settings it replaces.
     */
    @PutMapping
    SettingsBody put(@RequestBody SettingsRequest body) {
        DuplicateWords stored = configure.settings().map(Settings::dedupWords).orElseGet(DuplicateWords::defaults);
        return SettingsBody.from(configure.saveSettings(body.toDomain(stored)));
    }
}
