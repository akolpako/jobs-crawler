package io.github.akolpako.jobscrawler.application.place;

import io.github.akolpako.jobscrawler.application.port.out.place.PlaceRepository;
import io.github.akolpako.jobscrawler.application.port.out.place.TownRepository;
import io.github.akolpako.jobscrawler.application.port.out.shared.ConcurrentUpdateException;
import io.github.akolpako.jobscrawler.application.shared.OptimisticRetry;
import io.github.akolpako.jobscrawler.domain.place.Place;
import io.github.akolpako.jobscrawler.domain.place.PlaceTree;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Corrects the stored marks "possibly the same" by {@link LikelyDuplicates}: a mark may be older than the rule or than
 * the downloaded towns of its country. A place without a mark never gets one, as the user may have said it differs.
 */
final class DuplicateHints {

    private static final Logger log = LoggerFactory.getLogger(DuplicateHints.class);

    private final PlaceRepository places;
    private final TownRepository towns;

    DuplicateHints(PlaceRepository places, TownRepository towns) {
        this.places = places;
        this.towns = towns;
    }

    /** Never fails its caller: a mark it could not correct stays until the next time. */
    void correct() {
        try {
            List<Place> stored = places.findAll();
            List<Place> marked = stored.stream()
                    .filter(place -> place.possibleDuplicateOf() != null)
                    .toList();
            if (marked.isEmpty()) {
                return;
            }
            LikelyDuplicates duplicates =
                    new LikelyDuplicates(new PlaceTree(stored, List.of()), new PlaceDirectory(towns));
            long corrected = marked.stream()
                    .filter(place -> isWrong(place, duplicates))
                    .filter(place -> replaced(place, duplicates))
                    .count();
            if (corrected > 0) {
                log.info("Places no longer marked as the same as another town: {}", corrected);
            }
        } catch (RuntimeException e) {
            log.warn("The marks of possibly the same places were not corrected", e);
        }
    }

    private static boolean isWrong(Place place, LikelyDuplicates duplicates) {
        return Optional.ofNullable(place.possibleDuplicateOf())
                .flatMap(duplicates.tree()::byId)
                .filter(other -> duplicates.differ(place, other))
                .isPresent();
    }

    /**
     * Marks the place as the same as another similar one, or as none. Only a place made earlier is taken, as when this
     * one was made: a later one was compared with this one then, and the user may have said they differ.
     *
     * @return whether it was written; not when the place was changed meanwhile
     */
    private boolean replaced(Place judged, LikelyDuplicates duplicates) {
        String id = Objects.requireNonNull(judged.id(), "a stored place has an id");
        String other = duplicates
                .of(judged, stored -> stored.createdAt().isBefore(judged.createdAt()))
                .map(Place::id)
                .orElse(null);
        try {
            return OptimisticRetry.call(() -> places.findById(id)
                    .filter(stored -> sameAsJudged(stored, judged))
                    .map(stored -> places.update(stored.likely(other)))
                    .isPresent());
        } catch (ConcurrentUpdateException e) {
            log.warn("The mark of place {} was not corrected", id, e);
            return false;
        }
    }

    private static boolean sameAsJudged(Place stored, Place judged) {
        return Objects.equals(stored.possibleDuplicateOf(), judged.possibleDuplicateOf())
                && Objects.equals(stored.parentId(), judged.parentId())
                && stored.nameKey().equals(judged.nameKey());
    }
}
