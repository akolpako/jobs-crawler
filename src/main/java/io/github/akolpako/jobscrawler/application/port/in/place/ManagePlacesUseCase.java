package io.github.akolpako.jobscrawler.application.port.in.place;

import io.github.akolpako.jobscrawler.application.port.out.place.DuplicatePlaceException;
import io.github.akolpako.jobscrawler.application.port.out.shared.ConcurrentUpdateException;
import io.github.akolpako.jobscrawler.domain.place.Place;
import io.github.akolpako.jobscrawler.domain.place.PlaceAlias;
import io.github.akolpako.jobscrawler.domain.place.PlaceStep;
import io.github.akolpako.jobscrawler.domain.shared.Actor;
import io.github.akolpako.jobscrawler.domain.shared.IllegalTransitionException;
import io.github.akolpako.jobscrawler.domain.shared.InvalidValueException;
import java.util.List;

/** Marking spellings and correcting places. */
public interface ManagePlacesUseCase {

    /**
     * Marks a spelling; its vacancies get its places at once. A path finds the stored places it names and makes only
     * the missing ones; a new place like a stored one of its kind in its country is marked as possibly the same. A
     * path that ends in a region holding a city of its name gives that city.
     *
     * @return the spelling as stored
     * @throws UnknownSpellingException when no spelling has {@code key}
     * @throws InvalidValueException    when a path is wrong: an unknown id, a code that is not ISO or a region the
     *                                  server does not know, kinds out of order
     */
    PlaceAlias resolve(String key, PlaceAnswer answer, Actor by);

    /**
     * The place a path names, for a place the user adds without a spelling: the stored one, or a new one with the
     * missing places above it, by the rules of {@link #resolve}.
     *
     * @return the place as stored
     * @throws InvalidValueException when the path is empty or wrong
     */
    Place create(List<PlaceStep> path, Actor by);

    /**
     * Renames or moves a place, as stored with {@code version}; its vacancies stay. A city and the region of its name
     * are renamed together, both checked before either is written.
     *
     * @throws UnknownPlaceException     when the place or the new parent is not stored
     * @throws InvalidValueException     when the change breaks the rules of places
     * @throws ConcurrentUpdateException when the place changed since {@code version}
     * @throws DuplicatePlaceException   when another place has the new name there
     */
    Place edit(String id, PlaceEdit edit, long version);

    /**
     * Deletes a place nothing holds, as stored with {@code version}: no vacancies, spellings, places in it or
     * locations of sources. A city goes with the region of its name; a country with the file of its towns.
     *
     * @throws UnknownPlaceException       when the place is not stored
     * @throws IllegalTransitionException  when something holds it, saying what
     * @throws ConcurrentUpdateException   when the place changed since {@code version}
     */
    void delete(String id, long version);

    /**
     * Merges place {@code mergedId} into {@code keepId}: its spellings, the places of its vacancies, the source
     * locations linked to it (their queries stay) and the places in it move over, and it is removed last. A place in it whose name a place in {@code keepId} has already is merged
     * into that one the same way, down the tree. Only on the user's word.
     *
     * @return the kept place as stored
     * @throws UnknownPlaceException       when one of them is not stored
     * @throws InvalidValueException       when they are one place, of different kinds, or countries
     */
    Place merge(String keepId, String mergedId);

    /**
     * Takes the marking off a spelling: its vacancies lose their places and it waits for the agent again.
     *
     * @return the spelling as stored
     * @throws UnknownSpellingException when no spelling has {@code key}
     */
    PlaceAlias unmark(String key);
}
