package io.github.akolpako.jobscrawler.adapter.in.startup;

import io.github.akolpako.jobscrawler.application.port.in.place.TownFilesUseCase;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

/**
 * Starts the download of the towns of each stored country that has no file of them yet (one stored before the
 * server knew towns) or an outdated one. The downloads run in the background; on several instances one of them takes each.
 */
@Component
@Order(PresetLoader.ORDER + 3)
class TownFilesAtStartup implements ApplicationRunner {

    private final TownFilesUseCase towns;

    TownFilesAtStartup(TownFilesUseCase towns) {
        this.towns = towns;
    }

    @Override
    public void run(ApplicationArguments args) {
        towns.requestMissing();
    }
}
