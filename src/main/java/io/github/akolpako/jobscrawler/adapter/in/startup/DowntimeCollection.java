package io.github.akolpako.jobscrawler.adapter.in.startup;

import io.github.akolpako.jobscrawler.application.port.in.collect.CollectUseCase;
import io.github.akolpako.jobscrawler.application.port.in.config.ConfigureUseCase;
import io.github.akolpako.jobscrawler.domain.config.Schedule;
import io.github.akolpako.jobscrawler.domain.config.Settings;
import java.util.List;
import java.util.Optional;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.autoconfigure.condition.ConditionalOnBooleanProperty;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

/**
 * Starts a collection on startup when the last one that collected is more than a day old: the server missed the
 * schedule. An installation that never collected waits for its schedule or the user.
 * Runs last among the startup tasks, after the preset is loaded. Only with the schedule switched on, both by
 * {@code jobs.schedule.enabled} and in the settings. A collection that cannot start does not stop the server.
 */
@Component
@Order(PresetLoader.ORDER + 2)
@ConditionalOnBooleanProperty("jobs.schedule.enabled")
class DowntimeCollection implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(DowntimeCollection.class);

    private final ConfigureUseCase configure;
    private final CollectUseCase collect;

    DowntimeCollection(ConfigureUseCase configure, CollectUseCase collect) {
        this.configure = configure;
        this.collect = collect;
    }

    @Override
    public void run(ApplicationArguments args) {
        boolean scheduled = configure
                .settings()
                .map(Settings::schedule)
                .filter(Schedule::enabled)
                .isPresent();
        if (!scheduled) {
            return;
        }
        try {
            Optional<List<String>> started = collect.startAfterDowntime();
            started.ifPresent(runIds -> log.info("No collection for over a day, collecting now: runs {}", runIds));
        } catch (RuntimeException e) {
            log.error("The collection after downtime did not start", e);
        }
    }
}
