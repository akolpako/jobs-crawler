package io.github.akolpako.jobscrawler.application.fake;

import io.github.akolpako.jobscrawler.application.port.out.place.PlaceRepository;
import io.github.akolpako.jobscrawler.application.port.out.place.PlaceRepositoryContract;

class FakePlaceRepositoryContractTest extends PlaceRepositoryContract {

    private final FakePlaceRepository repository = new FakePlaceRepository();

    @Override
    protected PlaceRepository repository() {
        return repository;
    }
}
