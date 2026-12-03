package io.github.akolpako.jobscrawler.application.collect;

import io.github.akolpako.jobscrawler.application.port.out.collect.VacancySource;
import io.github.akolpako.jobscrawler.domain.config.SourceConfig;
import io.github.akolpako.jobscrawler.domain.run.CardsExpected;
import java.time.Clock;
import java.time.Duration;

/**
 * What every step of one source's collection run shares: the site, its limits, its requests and its record.
 *
 * @param period        how far back its searches look ({@link io.github.akolpako.jobscrawler.domain.config.SearchPeriod})
 * @param cardsExpected whether its searches should find cards, as the source's recent ones did
 */
record SourceRun(
        VacancySource source,
        SourceConfig config,
        Duration period,
        CardsExpected cardsExpected,
        PoliteCaller caller,
        CollectProgress progress,
        Clock clock) {

    String sourceId() {
        return source.id();
    }
}
