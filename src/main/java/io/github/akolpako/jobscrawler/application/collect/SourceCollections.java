package io.github.akolpako.jobscrawler.application.collect;

import io.github.akolpako.jobscrawler.application.port.out.collect.VacancySource;
import io.github.akolpako.jobscrawler.application.port.out.run.RunRepository;
import io.github.akolpako.jobscrawler.application.port.out.vacancy.VacancyRepository;
import io.github.akolpako.jobscrawler.domain.config.SearchPeriod;
import io.github.akolpako.jobscrawler.domain.config.Settings;
import io.github.akolpako.jobscrawler.domain.config.SourceConfig;
import io.github.akolpako.jobscrawler.domain.run.CardsExpected;
import io.github.akolpako.jobscrawler.domain.run.Run;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Set;

/**
 * Builds the collection run of one source; every run gets its own requests and its own throttle. Its searches look
 * back to the start of the source's last complete search and are expected to find cards when the last two did.
 */
public final class SourceCollections {

    private final CollectStores stores;
    private final Registries registries;
    private final SourcePacing pacing;
    private final CardScreeningParts cardParts;
    private final Clock clock;

    public SourceCollections(
            CollectStores stores,
            Registries registries,
            SourcePacing pacing,
            CardScreeningParts cardParts,
            Clock clock) {
        this.stores = stores;
        this.registries = registries;
        this.pacing = pacing;
        this.cardParts = cardParts;
        this.clock = clock;
    }

    SourceCollection create(
            VacancySource source, SourceConfig config, Settings settings, Set<String> appliedLinks, Run run) {
        RequestLog requests = new RequestLog(clock);
        VacancySource session = source.session(requests);
        VacancyRepository vacancies = stores.vacancies();
        RunRepository runs = stores.runs();
        CollectProgress progress = new CollectProgress(run, runs, requests, clock);
        PoliteCaller caller = pacing.caller(config, progress);
        List<Run> searched = runs.findRecentSearched(source.id(), CardsExpected.SEARCHES_COMPARED);
        Instant lastSearch = searched.isEmpty() ? null : searched.getFirst().startedAt();
        Duration period = SearchPeriod.since(lastSearch, clock.instant());
        SourceRun sourceRun =
                new SourceRun(session, config, period, CardsExpected.after(searched), caller, progress, clock);
        VacancyPages pages = new VacancyPages(sourceRun, vacancies);
        return new SourceCollection(
                progress,
                caller,
                new CardIntake(sourceRun, settings, appliedLinks, vacancies, registries),
                new SourceCollection.Steps(
                        new UnseenExpiry(sourceRun, vacancies, runs),
                        new CardScreening(sourceRun, pages, stores, cardParts, settings.language()),
                        new TextFetch(
                                sourceRun,
                                pages,
                                vacancies,
                                registries.duplicates().check(settings),
                                new TextOrder(stores.criteria())),
                        new OpenCheck(sourceRun, pages, vacancies)));
    }
}
