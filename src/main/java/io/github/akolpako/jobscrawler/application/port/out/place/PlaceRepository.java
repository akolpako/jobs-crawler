package io.github.akolpako.jobscrawler.application.port.out.place;

import io.github.akolpako.jobscrawler.application.port.out.shared.ConcurrentUpdateException;
import io.github.akolpako.jobscrawler.domain.place.AliasState.AliasKind;
import io.github.akolpako.jobscrawler.domain.place.Place;
import io.github.akolpako.jobscrawler.domain.place.PlaceAlias;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.Set;

/**
 * Stores places and the spellings of the sites. The code of a place is unique, and so is its name key among the
 * places of its kind under its parent: a region and a city of one name may stand in one country. A spelling is stored
 * under its key. Every write raises the version; a write of an older version is
 * refused.
 */
public interface PlaceRepository {

    /**
     * Stores a new place and assigns its id.
     *
     * @return the stored place with its id and first version
     * @throws IllegalArgumentException when the place already has an id
     * @throws DuplicatePlaceException  when a place with its code, or of its kind with its name key under its parent, is
     *                                  stored
     */
    Place insert(Place place);

    /**
     * Replaces a stored place.
     *
     * @return the place as stored, with its new version
     * @throws IllegalArgumentException  when the place has no id or no version
     * @throws ConcurrentUpdateException when the stored place has another version or is gone
     * @throws DuplicatePlaceException   when another place has its new code, or another of its kind its name key under its
     *                                   new parent
     */
    Place update(Place place);

    /**
     * Removes the place as it was read; nothing happens when it is gone already.
     *
     * @throws IllegalArgumentException  when the place has no id or no version
     * @throws ConcurrentUpdateException when the stored place has another version
     */
    void delete(Place place);

    Optional<Place> findById(String id);

    /**
     * The stored place {@code place} would clash with: the one with its code, or for a place without a code the
     * one of its kind with its name key under its parent.
     */
    Optional<Place> findSame(Place place);

    /** Ordered by kind from the country down, then by name. */
    List<Place> findAll();

    /**
     * Stores a spelling met for the first time.
     *
     * @return the stored spelling with its first version
     * @throws DuplicateAliasException when a spelling with its key is stored
     */
    PlaceAlias insertAlias(PlaceAlias alias);

    /**
     * Replaces a stored spelling.
     *
     * @return the spelling as stored, with its new version
     * @throws IllegalArgumentException  when the spelling has no version
     * @throws ConcurrentUpdateException when the stored spelling has another version or is gone
     */
    PlaceAlias updateAlias(PlaceAlias alias);

    Optional<PlaceAlias> findAlias(String key);

    /** The stored spellings of {@code keys}, in no particular order; unknown keys are left out. */
    List<PlaceAlias> findAliasesByKeys(Collection<String> keys);

    /** The spellings in one of the states {@code kinds}, by key. */
    List<PlaceAlias> findAliasesByKind(Collection<AliasKind> kinds);

    /** The spellings {@linkplain PlaceAlias#leftToUser left to the user}, by key. */
    default List<PlaceAlias> findAliasesLeftToUser() {
        return findAliasesByKind(Set.of(AliasKind.UNSURE, AliasKind.AMBIGUOUS, AliasKind.PENDING)).stream()
                .filter(PlaceAlias::leftToUser)
                .toList();
    }

    /** The spellings resolved to place {@code placeId}, alone or with others, by key. */
    List<PlaceAlias> findAliasesOfPlace(String placeId);
}
