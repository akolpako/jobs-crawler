package io.github.akolpako.jobscrawler.application.fake;

import io.github.akolpako.jobscrawler.application.port.out.place.PlaceRepository;
import io.github.akolpako.jobscrawler.domain.place.AliasState.AliasKind;
import io.github.akolpako.jobscrawler.domain.place.Place;
import io.github.akolpako.jobscrawler.domain.place.PlaceAlias;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

public abstract class ForwardingPlaceRepository implements PlaceRepository {

    private final PlaceRepository delegate;

    protected ForwardingPlaceRepository(PlaceRepository delegate) {
        this.delegate = delegate;
    }

    @Override
    public Place insert(Place place) {
        return delegate.insert(place);
    }

    @Override
    public Place update(Place place) {
        return delegate.update(place);
    }

    @Override
    public void delete(Place place) {
        delegate.delete(place);
    }

    @Override
    public Optional<Place> findById(String id) {
        return delegate.findById(id);
    }

    @Override
    public Optional<Place> findSame(Place place) {
        return delegate.findSame(place);
    }

    @Override
    public List<Place> findAll() {
        return delegate.findAll();
    }

    @Override
    public PlaceAlias insertAlias(PlaceAlias alias) {
        return delegate.insertAlias(alias);
    }

    @Override
    public PlaceAlias updateAlias(PlaceAlias alias) {
        return delegate.updateAlias(alias);
    }

    @Override
    public Optional<PlaceAlias> findAlias(String key) {
        return delegate.findAlias(key);
    }

    @Override
    public List<PlaceAlias> findAliasesByKeys(Collection<String> keys) {
        return delegate.findAliasesByKeys(keys);
    }

    @Override
    public List<PlaceAlias> findAliasesByKind(Collection<AliasKind> kinds) {
        return delegate.findAliasesByKind(kinds);
    }

    @Override
    public List<PlaceAlias> findAliasesOfPlace(String placeId) {
        return delegate.findAliasesOfPlace(placeId);
    }
}
