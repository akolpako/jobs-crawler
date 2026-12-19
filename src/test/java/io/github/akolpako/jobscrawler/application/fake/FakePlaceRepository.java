package io.github.akolpako.jobscrawler.application.fake;

import io.github.akolpako.jobscrawler.application.port.out.place.DuplicateAliasException;
import io.github.akolpako.jobscrawler.application.port.out.place.DuplicatePlaceException;
import io.github.akolpako.jobscrawler.application.port.out.place.PlaceRepository;
import io.github.akolpako.jobscrawler.application.port.out.shared.ConcurrentUpdateException;
import io.github.akolpako.jobscrawler.application.port.out.shared.StoreRefusal;
import io.github.akolpako.jobscrawler.domain.place.AliasState.AliasKind;
import io.github.akolpako.jobscrawler.domain.place.Place;
import io.github.akolpako.jobscrawler.domain.place.PlaceAlias;
import java.util.Collection;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.TreeMap;
import java.util.function.Predicate;

/** Thread-safe, so tests can run use cases in parallel over it. */
public final class FakePlaceRepository implements PlaceRepository {

    private final Map<String, Place> places = new TreeMap<>();
    private final Map<String, PlaceAlias> aliases = new TreeMap<>();
    private int nextId = 1;

    @Override
    public synchronized Place insert(Place place) {
        if (place.id() != null) {
            throw new IllegalArgumentException("Place " + place.id() + " is already stored");
        }
        if (place.version() != null) {
            throw new IllegalArgumentException("A new place has no version");
        }
        requireFree(place, null);
        Place stored = place.stored("p" + nextId++, 0L);
        places.put(stored.id(), stored);
        return stored;
    }

    @Override
    public synchronized Place update(Place place) {
        String id = place.id();
        Long version = place.version();
        if (id == null || version == null) {
            throw new IllegalArgumentException("Place is not stored yet");
        }
        Place current = places.get(id);
        if (current == null || !version.equals(current.version())) {
            throw new ConcurrentUpdateException(StoreRefusal.PLACE_CHANGED.with(id));
        }
        requireFree(place, id);
        Place stored = place.stored(id, version + 1);
        places.put(id, stored);
        return stored;
    }

    @Override
    public synchronized void delete(Place place) {
        String id = place.id();
        Long version = place.version();
        if (id == null || version == null) {
            throw new IllegalArgumentException("Place is not stored yet");
        }
        Place current = places.get(id);
        if (current == null) {
            return;
        }
        if (!version.equals(current.version())) {
            throw new ConcurrentUpdateException(StoreRefusal.PLACE_CHANGED.with(id));
        }
        places.remove(id);
    }

    @Override
    public synchronized Optional<Place> findById(String id) {
        return Optional.ofNullable(places.get(id));
    }

    @Override
    public synchronized Optional<Place> findSame(Place place) {
        String code = place.code();
        Predicate<Place> same = code != null ? other -> code.equals(other.code()) : sameNameAndKind(place);
        return places.values().stream().filter(same).findFirst();
    }

    @Override
    public synchronized List<Place> findAll() {
        return places.values().stream()
                .sorted(Comparator.comparing(Place::kind).thenComparing(Place::name, String.CASE_INSENSITIVE_ORDER))
                .toList();
    }

    @Override
    public synchronized PlaceAlias insertAlias(PlaceAlias alias) {
        if (alias.version() != null) {
            throw new IllegalArgumentException("A new spelling has no version");
        }
        if (aliases.containsKey(alias.key())) {
            throw new DuplicateAliasException(alias.key());
        }
        PlaceAlias stored = alias.stored(0L);
        aliases.put(alias.key(), stored);
        return stored;
    }

    @Override
    public synchronized PlaceAlias updateAlias(PlaceAlias alias) {
        Long version = alias.version();
        if (version == null) {
            throw new IllegalArgumentException("Spelling " + alias.key() + " is not stored yet");
        }
        PlaceAlias current = aliases.get(alias.key());
        if (current == null || !version.equals(current.version())) {
            throw new ConcurrentUpdateException(StoreRefusal.SPELLING_CHANGED.with(alias.key()));
        }
        PlaceAlias stored = alias.stored(version + 1);
        aliases.put(alias.key(), stored);
        return stored;
    }

    @Override
    public synchronized Optional<PlaceAlias> findAlias(String key) {
        return Optional.ofNullable(aliases.get(key));
    }

    @Override
    public synchronized List<PlaceAlias> findAliasesByKeys(Collection<String> keys) {
        return aliases.values().stream()
                .filter(alias -> keys.contains(alias.key()))
                .toList();
    }

    @Override
    public synchronized List<PlaceAlias> findAliasesByKind(Collection<AliasKind> kinds) {
        return aliases.values().stream()
                .filter(alias -> kinds.contains(alias.state().kind()))
                .toList();
    }

    @Override
    public synchronized List<PlaceAlias> findAliasesOfPlace(String placeId) {
        return aliases.values().stream()
                .filter(alias -> alias.state().placeIds().contains(placeId))
                .toList();
    }

    /** The stored place {@code id}; throws when it is gone. */
    public synchronized Place get(String id) {
        return Objects.requireNonNull(places.get(id), "no place " + id);
    }

    /** The stored spelling {@code key}; throws when it is gone. */
    public synchronized PlaceAlias getAlias(String key) {
        return Objects.requireNonNull(aliases.get(key), "no spelling " + key);
    }

    private void requireFree(Place place, String ownId) {
        if (places.values().stream()
                .anyMatch(clashesWith(place).and(other -> !other.id().equals(ownId)))) {
            throw new DuplicatePlaceException(place.name());
        }
    }

    private static Predicate<Place> clashesWith(Place place) {
        String code = place.code();
        return sameNameAndKind(place).or(other -> code != null && code.equals(other.code()));
    }

    private static Predicate<Place> sameNameAndKind(Place place) {
        return other -> Objects.equals(other.parentId(), place.parentId())
                && other.kind() == place.kind()
                && other.nameKey().equals(place.nameKey());
    }
}
