package io.github.akolpako.jobscrawler.adapter.in.startup;

import io.github.akolpako.jobscrawler.application.port.in.config.ConfigureUseCase;
import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

/**
 * Stores the default config, switched off, of every source adapter the database has no config for. Runs after the
 * preset, so a preset's own config of a source wins, and before the collection after downtime. A full import does the
 * same for the database it brings.
 */
@Component
@Order(PresetLoader.ORDER + 1)
class SourceDefaults implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(SourceDefaults.class);

    private final ConfigureUseCase configure;

    SourceDefaults(ConfigureUseCase configure) {
        this.configure = configure;
    }

    @Override
    public void run(ApplicationArguments args) {
        List<String> added = configure.addMissingSources();
        if (!added.isEmpty()) {
            log.info("Added switched off sources for the adapters without a config: {}", added);
        }
    }
}
