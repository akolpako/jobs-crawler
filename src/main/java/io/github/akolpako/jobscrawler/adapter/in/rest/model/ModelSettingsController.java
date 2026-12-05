package io.github.akolpako.jobscrawler.adapter.in.rest.model;

import io.github.akolpako.jobscrawler.application.port.in.model.ConfigureModelUseCase;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** The AI settings of this machine as a whole. */
@RestController
@RequestMapping("/api/model/settings")
class ModelSettingsController {

    private final ConfigureModelUseCase configure;

    ModelSettingsController(ConfigureModelUseCase configure) {
        this.configure = configure;
    }

    @GetMapping
    ModelSettingsBody get() {
        return ModelSettingsBody.from(configure.settings());
    }

    /** Replaces the settings stored with the {@code version} of the body; 409 when someone saved in between. */
    @PutMapping
    ModelSettingsBody put(@RequestBody ModelSettingsRequest body) {
        return ModelSettingsBody.from(configure.saveSettings(body.toDomain()));
    }
}
