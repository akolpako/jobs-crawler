package io.github.akolpako.jobscrawler.adapter.in.startup;

import io.github.akolpako.jobscrawler.application.port.in.config.LoadPresetUseCase;
import io.github.akolpako.jobscrawler.application.port.in.config.PresetLoad;
import java.nio.file.Path;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

/**
 * Fills what the database lacks from the preset in {@code JOBS_PRESET} on startup.
 *
 * <p>An empty {@code JOBS_PRESET} is the same as none: Compose sets it so when no preset directory is given, and
 * the first start then opens the onboarding.
 *
 * <p>An unreadable preset stops the server: starting without it would hide the mistake.
 */
@Component
@Order(PresetLoader.ORDER)
@EnableConfigurationProperties(PresetProperties.class)
class PresetLoader implements ApplicationRunner {

    /** After the recovery of interrupted runs and the index of open runs. */
    static final int ORDER = 10;

    private static final Logger log = LoggerFactory.getLogger(PresetLoader.class);

    private final LoadPresetUseCase loadPreset;
    private final PresetProperties properties;

    PresetLoader(LoadPresetUseCase loadPreset, PresetProperties properties) {
        this.loadPreset = loadPreset;
        this.properties = properties;
    }

    @Override
    public void run(ApplicationArguments args) {
        Path preset = properties.preset();
        if (preset == null || preset.toString().isEmpty()) {
            log.info("JOBS_PRESET is not set, no preset to load");
            return;
        }
        PresetLoad load = loadPreset.load(preset);
        if (load.nothingAdded()) {
            log.info("Database has everything from preset {}", preset.toAbsolutePath());
        } else {
            log.info(
                    "Added from preset {}: settings {}, sources {}, criteria {}, companies {}",
                    preset.toAbsolutePath(),
                    load.settings(),
                    load.sources(),
                    load.criteria(),
                    load.companies());
        }
    }
}
