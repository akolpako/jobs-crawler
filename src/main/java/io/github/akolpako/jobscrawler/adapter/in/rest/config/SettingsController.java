package io.github.akolpako.jobscrawler.adapter.in.rest.config;

import io.github.akolpako.jobscrawler.adapter.in.rest.shared.NotFoundException;
import io.github.akolpako.jobscrawler.adapter.in.rest.shared.RestRefusal;
import io.github.akolpako.jobscrawler.adapter.in.scheduler.ServerSchedule;
import io.github.akolpako.jobscrawler.application.port.in.config.ConfigureUseCase;
import io.github.akolpako.jobscrawler.domain.config.Settings;
import io.github.akolpako.jobscrawler.domain.duplicate.DuplicateWords;
import io.github.akolpako.jobscrawler.domain.shared.MainLanguage;
import java.util.Optional;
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
    private final ServerSchedule serverSchedule;

    SettingsController(ConfigureUseCase configure, ServerSchedule serverSchedule) {
        this.configure = configure;
        this.serverSchedule = serverSchedule;
    }

    /** 404 until a preset or an archive configures the database. */
    @GetMapping
    SettingsBody get() {
        return configure
                .settings()
                .map(this::body)
                .orElseThrow(() -> new NotFoundException(RestRefusal.NO_SETTINGS.with()));
    }

    /**
     * Replaces the settings stored with the {@code version} of the body and answers them with the new version; 409
     * when someone saved in between. A list of words of the duplicates or a language the body omits keeps its stored value: the
     * save checks the version, so the values read here belong to the settings it replaces.
     */
    @PutMapping
    SettingsBody put(@RequestBody SettingsRequest body) {
        Optional<Settings> stored = configure.settings();
        DuplicateWords words = stored.map(Settings::dedupWords).orElseGet(DuplicateWords::defaults);
        MainLanguage language = stored.map(Settings::language).orElse(MainLanguage.EN);
        return body(configure.saveSettings(body.toDomain(words, language)));
    }

    private SettingsBody body(Settings settings) {
        return SettingsBody.from(settings, serverSchedule.runs());
    }
}
