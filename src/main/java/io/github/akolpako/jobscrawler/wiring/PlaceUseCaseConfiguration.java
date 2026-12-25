package io.github.akolpako.jobscrawler.wiring;

import io.github.akolpako.jobscrawler.application.place.CityPlacesService;
import io.github.akolpako.jobscrawler.application.place.PlaceLocator;
import io.github.akolpako.jobscrawler.application.place.PlaceSearchService;
import io.github.akolpako.jobscrawler.application.place.PlaceService;
import io.github.akolpako.jobscrawler.application.place.PlaceStores;
import io.github.akolpako.jobscrawler.application.place.SourceCountries;
import io.github.akolpako.jobscrawler.application.place.SourceNames;
import io.github.akolpako.jobscrawler.application.place.SpellingQueue;
import io.github.akolpako.jobscrawler.application.place.SpellingRecognition;
import io.github.akolpako.jobscrawler.application.place.TownFileService;
import io.github.akolpako.jobscrawler.application.place.UserCountries;
import io.github.akolpako.jobscrawler.application.port.in.place.RecognizeSpellingsUseCase;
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
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/** The beans of the places. */
@Configuration(proxyBeanMethods = false)
class PlaceUseCaseConfiguration {

    @Bean
    PlaceLocator placeLocator(
            PlaceRepository places, VacancyRepository vacancies, SpellingRecognition recognition, Clock clock) {
        return new PlaceLocator(places, vacancies, recognition, clock);
    }

    @Bean
    SpellingRecognition spellingRecognition(
            PlaceStores stores, TownFileService towns, SourceCountries ofSites, Clock clock) {
        return new SpellingRecognition(stores, towns, ofSites, clock);
    }

    @Bean
    SourceCountries sourceCountries(List<VacancySource> adapters) {
        return new SourceCountries(
                adapters.stream().collect(Collectors.toMap(VacancySource::id, VacancySource::countries)));
    }

    @Bean
    PlaceStores placeStores(PlaceRepository places, VacancyRepository vacancies, SourceConfigRepository sources) {
        return new PlaceStores(places, vacancies, sources);
    }

    @Bean
    UserCountries userCountries(PlaceRepository places, SourceConfigRepository sources, SourceCountries ofSites) {
        return new UserCountries(places, sources, ofSites);
    }

    /** Downloads run on Spring Boot's application task executor. */
    @Bean
    TownDownloads townDownloads(
            @Qualifier("applicationTaskExecutor") Executor executor,
            ObjectProvider<RecognizeSpellingsUseCase> spellings) {
        return new TownDownloads(executor, spellings::getObject);
    }

    @Bean
    TownFileService townFileService(
            UserCountries userCountries,
            TownRepository towns,
            TownFileSource source,
            TownDownloads downloads,
            Clock clock) {
        return new TownFileService(userCountries, towns, source, downloads::run, clock);
    }

    @Bean
    SpellingQueue spellingQueue(PlaceStores stores, TownFileService towns, SourceCountries ofSites, Clock clock) {
        return new SpellingQueue(stores, towns, ofSites, clock);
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
