package io.github.akolpako.jobscrawler.domain.place;

import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.function.Predicate;
import org.jspecify.annotations.Nullable;

/**
 * The stored places and the spellings that name one place each, read once for one call: finds the place a step of a
 * path means, says which place a new one looks like, and walks up the tree.
 */
public final class PlaceTree {

    private final Map<String, Place> places;
    private final Map<String, String> spellings;

    /**
     * @param aliases the stored spellings; only those resolved to one place help to find a place by name
     */
    public PlaceTree(Collection<Place> places, Collection<PlaceAlias> aliases) {
        this.places = new LinkedHashMap<>();
        places.forEach(place -> this.places.put(Objects.requireNonNull(place.id(), "a stored place has an id"), place));
        this.spellings = new LinkedHashMap<>();
        for (PlaceAlias alias : aliases) {
            List<String> ids = alias.state().placeIds();
            if (ids.size() == 1) {
                spellings.put(alias.key(), ids.getFirst());
            }
        }
    }

    /** Every place, the stored ones in the order read and those added after them. */
    public List<Place> places() {
        return List.copyOf(places.values());
    }

    public Optional<Place> byId(String id) {
        return Optional.ofNullable(places.get(id));
    }

    /** Takes in a place just stored. */
    public void add(Place stored) {
        places.put(Objects.requireNonNull(stored.id(), "a stored place has an id"), stored);
    }

    public Optional<Place> countryByCode(String code) {
        return byCode(PlaceKind.COUNTRY, code);
    }

    /**
     * The stored place a step by kind means in {@code parent}: a region by its code wherever it stands, so another
     * name does not make a second one; a city or a district by the key of its name under the parent, or by a
     * spelling of one place of that kind under the parent ({@code Genf} for {@code Genève}).
     */
    public Optional<Place> find(PlaceKind kind, @Nullable String code, String name, Place parent) {
        if (kind == PlaceKind.REGION && code != null) {
            return byCode(kind, code);
        }
        Optional<String> key = PlaceKey.of(name);
        if (key.isEmpty()) {
            return Optional.empty();
        }
        String parentId = parent.id();
        Optional<Place> named = places.values().stream()
                .filter(place -> place.kind() == kind
                        && Objects.equals(place.parentId(), parentId)
                        && place.nameKey().equals(key.get()))
                .findFirst();
        if (named.isPresent()) {
            return named;
        }
        return Optional.ofNullable(spellings.get(key.get()))
                .map(places::get)
                .filter(place -> place.kind() == kind && Objects.equals(place.parentId(), parentId));
    }

    /**
     * The place that stands for {@code place} in vacancies: a region holding a city of its name is that city
     * ({@code Kanton Zug} is the city of Zug), any other place is itself.
     */
    public Place settled(Place place) {
        if (place.kind() != PlaceKind.REGION) {
            return place;
        }
        return cityNamedLike(place).orElse(place);
    }

    /** The city in {@code region} with the region's name. */
    public Optional<Place> cityNamedLike(Place region) {
        String regionId = region.id();
        return places.values().stream()
                .filter(place -> place.kind() == PlaceKind.CITY
                        && Objects.equals(place.parentId(), regionId)
                        && place.nameKey().equals(region.nameKey()))
                .findFirst();
    }

    /**
     * A stored place of the same kind in the same country with a {@linkplain SimilarNames similar} name, under any
     * parent; one with the same key first. Countries are told apart by their code and are never similar.
     */
    public Optional<Place> similarTo(Place candidate) {
        return similarTo(candidate, place -> true);
    }

    /** The same among the places {@code comparable} takes. */
    public Optional<Place> similarTo(Place candidate, Predicate<Place> comparable) {
        if (candidate.kind() == PlaceKind.COUNTRY) {
            return Optional.empty();
        }
        Optional<Place> country = countryOf(candidate);
        List<Place> similar = places.values().stream()
                .filter(place -> place.kind() == candidate.kind()
                        && !Objects.equals(place.id(), candidate.id())
                        && countryOf(place).equals(country)
                        && SimilarNames.similar(place.nameKey(), candidate.nameKey())
                        && comparable.test(place))
                .toList();
        return similar.stream()
                .filter(place -> place.nameKey().equals(candidate.nameKey()))
                .findFirst()
                .or(() -> similar.stream().findFirst());
    }

    /** The place and the places it stands in, from the place up to its country. */
    public List<Place> path(Place place) {
        List<Place> path = new ArrayList<>();
        Place current = place;
        while (current != null && path.size() <= PlaceKind.values().length) {
            path.add(current);
            String parentId = current.parentId();
            current = parentId == null ? null : places.get(parentId);
        }
        return path;
    }

    /** The places that stand directly in {@code place}. */
    public List<Place> children(Place place) {
        String id = place.id();
        return places.values().stream()
                .filter(child -> Objects.equals(child.parentId(), id))
                .toList();
    }

    private Optional<Place> countryOf(Place place) {
        return path(place).stream()
                .filter(step -> step.kind() == PlaceKind.COUNTRY)
                .findFirst();
    }

    /** The stored place of {@code kind} with {@code code}: a country or a region. */
    public Optional<Place> byCode(PlaceKind kind, String code) {
        String upper = code.strip().toUpperCase(Locale.ROOT);
        return places.values().stream()
                .filter(place -> place.kind() == kind && upper.equals(place.code()))
                .findFirst();
    }
}
