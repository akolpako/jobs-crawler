package io.github.akolpako.jobscrawler.application.fake;

import io.github.akolpako.jobscrawler.application.place.SourceCountries;
import io.github.akolpako.jobscrawler.application.place.TownFileService;
import io.github.akolpako.jobscrawler.application.place.UserCountries;
import io.github.akolpako.jobscrawler.application.port.out.place.PlaceRepository;
import io.github.akolpako.jobscrawler.application.port.out.place.TownRepository;
import io.github.akolpako.jobscrawler.application.port.out.shared.ConcurrentUpdateException;
import io.github.akolpako.jobscrawler.application.port.out.shared.StoreRefusal;
import io.github.akolpako.jobscrawler.domain.place.Town;
import io.github.akolpako.jobscrawler.domain.place.TownFile;
import java.time.Clock;
import java.time.Instant;
import java.util.Collection;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.TreeMap;
import java.util.stream.Stream;

/** Thread-safe, so a download on another thread can write while a test reads. */
public final class FakeTownRepository implements TownRepository {

    private static final Comparator<Town> LARGER_FIRST =
            Comparator.comparingLong(Town::population).reversed().thenComparing(Town::id);

    private final Map<String, TownFile> files = new TreeMap<>();
    private final Map<String, Town> towns = new TreeMap<>();

    /** The downloads of town files into this repository from the saved files, run at once on the caller's thread. */
    public TownFileService downloads(PlaceRepository places, Clock clock) {
        return downloads(
                new UserCountries(places, new FakeSourceConfigRepository(), new SourceCountries(Map.of())), clock);
    }

    /** As {@link #downloads(PlaceRepository, Clock)}, with countries that are the user's. */
    public TownFileService downloads(UserCountries countries, Clock clock) {
        return new TownFileService(countries, this, new FakeTownFileSource(), Runnable::run, clock);
    }

    /** Stores {@code found} as the downloaded towns of {@code country}, all it has. */
    public void ready(String country, Instant at, Town... found) {
        insertFile(TownFile.loading(country, at).ready(at, found.length));
        insertTowns(List.of(found));
    }

    @Override
    public synchronized Optional<TownFile> findFile(String country) {
        return Optional.ofNullable(files.get(country));
    }

    @Override
    public synchronized List<TownFile> findFiles() {
        return List.copyOf(files.values());
    }

    @Override
    public synchronized TownFile insertFile(TownFile file) {
        if (file.version() != null) {
            throw new IllegalArgumentException("A new town file has no version");
        }
        if (files.containsKey(file.country())) {
            throw new ConcurrentUpdateException(StoreRefusal.TOWNS_STORED.with(file.country()));
        }
        TownFile stored = file.stored(0L);
        files.put(file.country(), stored);
        return stored;
    }

    @Override
    public synchronized TownFile updateFile(TownFile file) {
        Long version = file.version();
        if (version == null) {
            throw new IllegalArgumentException("Town file " + file.country() + " has no version");
        }
        TownFile current = files.get(file.country());
        if (current == null || !version.equals(current.version())) {
            throw new ConcurrentUpdateException(StoreRefusal.TOWNS_CHANGED.with(file.country()));
        }
        TownFile stored = file.stored(version + 1);
        files.put(file.country(), stored);
        return stored;
    }

    @Override
    public synchronized void deleteFile(String country) {
        deleteTowns(country);
        files.remove(country);
    }

    @Override
    public synchronized void deleteTowns(String country) {
        towns.values().removeIf(town -> town.country().equals(country));
    }

    @Override
    public synchronized void insertTowns(List<Town> batch) {
        batch.forEach(town -> towns.put(town.id(), town));
    }

    @Override
    public synchronized List<Town> findTownsStartingWith(Collection<String> countries, String prefix, int limit) {
        return startingWith(countries, prefix).sorted(LARGER_FIRST).limit(limit).toList();
    }

    @Override
    public synchronized long countTownsStartingWith(Collection<String> countries, String prefix) {
        return startingWith(countries, prefix).count();
    }

    @Override
    public synchronized List<Town> findTownsNamed(String country, String key) {
        return towns.values().stream()
                .filter(town -> town.country().equals(country) && town.keys().contains(key))
                .sorted(LARGER_FIRST)
                .toList();
    }

    private Stream<Town> startingWith(Collection<String> countries, String prefix) {
        return towns.values().stream()
                .filter(town -> countries.contains(town.country())
                        && town.keys().stream().anyMatch(key -> key.startsWith(prefix)));
    }
}
