package io.github.akolpako.jobscrawler.application.fake;

import io.github.akolpako.jobscrawler.application.port.out.place.TownRepository;
import io.github.akolpako.jobscrawler.domain.place.Town;
import io.github.akolpako.jobscrawler.domain.place.TownFile;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

/** Forwards every call, for a test that changes one of them. */
public abstract class ForwardingTownRepository implements TownRepository {

    private final TownRepository delegate;

    protected ForwardingTownRepository(TownRepository delegate) {
        this.delegate = delegate;
    }

    @Override
    public Optional<TownFile> findFile(String country) {
        return delegate.findFile(country);
    }

    @Override
    public List<TownFile> findFiles() {
        return delegate.findFiles();
    }

    @Override
    public TownFile insertFile(TownFile file) {
        return delegate.insertFile(file);
    }

    @Override
    public TownFile updateFile(TownFile file) {
        return delegate.updateFile(file);
    }

    @Override
    public void deleteFile(String country) {
        delegate.deleteFile(country);
    }

    @Override
    public void deleteTowns(String country) {
        delegate.deleteTowns(country);
    }

    @Override
    public void insertTowns(List<Town> towns) {
        delegate.insertTowns(towns);
    }

    @Override
    public List<Town> findTownsStartingWith(Collection<String> countries, String prefix, int limit) {
        return delegate.findTownsStartingWith(countries, prefix, limit);
    }

    @Override
    public long countTownsStartingWith(Collection<String> countries, String prefix) {
        return delegate.countTownsStartingWith(countries, prefix);
    }

    @Override
    public List<Town> findTownsNamed(String country, String key) {
        return delegate.findTownsNamed(country, key);
    }
}
