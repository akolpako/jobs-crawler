package io.github.akolpako.jobscrawler.wiring;

import io.github.akolpako.jobscrawler.application.place.CityPlacesService;
import io.github.akolpako.jobscrawler.application.place.PlaceLocator;
import io.github.akolpako.jobscrawler.application.place.PlaceSearchService;
import io.github.akolpako.jobscrawler.application.place.PlaceService;
import io.github.akolpako.jobscrawler.application.place.PlaceStores;
import io.github.akolpako.jobscrawler.application.place.SourceNames;
import io.github.akolpako.jobscrawler.application.place.SpellingQueue;
import io.github.akolpako.jobscrawler.application.place.TownFileService;
import io.github.akolpako.jobscrawler.application.port.out.collect.VacancySource;
import io.github.akolpako.jobscrawler.application.port.out.config.SourceConfigRepository;
import io.github.akolpako.jobscrawler.application.port.out.place.PlaceRepository;
import io.github.akolpako.jobscrawler.application.port.out.place.TownFileSource;
import io.github.akolpako.jobscrawler.application.port.out.place.TownRepository;
import io.github.akolpako.jobscrawler.application.port.out.vacancy.VacancyRepository;
import java.time.Clock;
import java.util.List;
import java.util.concurrent.Executor;
import java.util.stream.Collectors;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/** The beans of the places. */
@Configuration(proxyBeanMethods = false)
class PlaceUseCaseConfiguration {

    @Bean
    PlaceLocator placeLocator(PlaceRepository places, VacancyRepository vacancies, Clock clock) {
        return new PlaceLocator(places, vacancies, clock);
    }

    @Bean
    PlaceStores placeStores(PlaceRepository places, VacancyRepository vacancies, SourceConfigRepository sources) {
        return new PlaceStores(places, vacancies, sources);
    }

    /** Downloads run on Spring Boot's application task executor. */
    @Bean
    TownFileService townFileService(
            PlaceRepository places,
            TownRepository towns,
            TownFileSource source,
            @Qualifier("applicationTaskExecutor") Executor executor,
            Clock clock) {
        return new TownFileService(places, towns, source, executor, clock);
    }

    @Bean
    SpellingQueue spellingQueue(PlaceStores stores, TownFileService towns, Clock clock) {
        return new SpellingQueue(stores, towns, clock);
    }

    @Bean
    PlaceService placeService(PlaceStores stores, TownFileService towns, List<VacancySource> adapters, Clock clock) {
        return new PlaceService(
                stores,
                towns,
                new SourceNames(adapters.stream()
                        .collect(Collectors.toMap(
                                VacancySource::id, adapter -> adapter.badge().name()))),
                clock);
    }

    @Bean
    CityPlacesService cityPlacesService(PlaceRepository places) {
        return new CityPlacesService(places);
    }

    @Bean
    PlaceSearchService placeSearchService(PlaceRepository places, TownRepository towns) {
        return new PlaceSearchService(places, towns);
    }
}
