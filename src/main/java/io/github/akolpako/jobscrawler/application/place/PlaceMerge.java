package io.github.akolpako.jobscrawler.application.place;

import io.github.akolpako.jobscrawler.application.port.in.place.UnknownPlaceException;
import io.github.akolpako.jobscrawler.application.port.out.config.SourceConfigRepository;
import io.github.akolpako.jobscrawler.application.port.out.place.PlaceRepository;
import io.github.akolpako.jobscrawler.application.shared.OptimisticRetry;
import io.github.akolpako.jobscrawler.domain.config.SourceConfig;
import io.github.akolpako.jobscrawler.domain.place.Place;
import io.github.akolpako.jobscrawler.domain.place.PlaceKind;
import io.github.akolpako.jobscrawler.domain.place.PlaceRefusal;
import io.github.akolpako.jobscrawler.domain.place.PlaceTree;
import io.github.akolpako.jobscrawler.domain.shared.InvalidValueException;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.Optional;

/**
 * Merges two places in the order of a merge of companies: the kept place is written first, then the spellings, the
 * places of the vacancies, the locations of the sources and the places inside move over, and the merged place is removed last with the version it
 * was read with. A place inside the merged one whose name a place inside the kept one has already is merged into
 * that one the same way, down the tree. When it changed meanwhile, the whole merge is done again from both stored places; every step finds
 * done what an earlier attempt did, so a merge that stopped midway is finished by calling it again.
 */
final class PlaceMerge {

    private final PlaceRepository places;
    private final SpellingMarks marks;
    private final SourceConfigRepository sources;

    PlaceMerge(PlaceRepository places, SpellingMarks marks, SourceConfigRepository sources) {
        this.places = places;
        this.marks = marks;
        this.sources = sources;
    }

    Place merge(String keepId, String mergedId) {
        if (keepId.equals(mergedId)) {
            throw new InvalidValueException(PlaceRefusal.SELF_MERGE.with());
        }
        return OptimisticRetry.call(() -> {
            Place merged = places.findById(mergedId).orElseThrow(() -> new UnknownPlaceException(mergedId));
            Place keep = places.findById(keepId).orElseThrow(() -> new UnknownPlaceException(keepId));
            requireMergeable(keep, merged);
            PlaceTree tree = new PlaceTree(places.findAll(), List.of());
            List<Place> inside = tree.children(merged);
            Place kept = places.update(
                    keep.likely(mergedId.equals(keep.possibleDuplicateOf()) ? null : keep.possibleDuplicateOf()));
            marks.replacePlace(mergedId, keepId);
            relinkLocations(mergedId, keepId);
            inside.forEach(child -> takeIn(child, kept, tree));
            relinkLikely(mergedId, keepId, tree);
            places.delete(merged);
            return places.findById(keepId).orElse(kept);
        });
    }

    private static void requireMergeable(Place keep, Place merged) {
        if (keep.kind() != merged.kind()) {
            throw new InvalidValueException(PlaceRefusal.MERGE_KINDS.with(
                    merged.name(), PlaceRefusal.kind(merged.kind()), keep.name(), PlaceRefusal.kind(keep.kind())));
        }
        if (keep.kind() == PlaceKind.COUNTRY) {
            throw new InvalidValueException(PlaceRefusal.MERGE_COUNTRIES.with());
        }
    }

    /** Moves {@code child} into {@code kept}, or merges it into the place of its name that {@code kept} holds. */
    private void takeIn(Place child, Place kept, PlaceTree tree) {
        String childId = Objects.requireNonNull(child.id(), "a stored place has an id");
        Optional<Place> sameName =
                tree.find(child.kind(), child.code(), child.name(), kept).filter(same -> !childId.equals(same.id()));
        if (sameName.isPresent()) {
            merge(Objects.requireNonNull(sameName.get().id(), "a stored place has an id"), childId);
            return;
        }
        moveInto(child, kept);
    }

    private void moveInto(Place child, Place kept) {
        String childId = Objects.requireNonNull(child.id(), "a stored place has an id");
        OptimisticRetry.run(() -> places.findById(childId)
                .filter(stored -> !Objects.equals(stored.parentId(), kept.id()))
                .ifPresent(stored -> places.update(stored.edited(null, kept))));
    }

    /** Only the place moves: the query a source sends stays, so a merge never changes a search. */
    private void relinkLocations(String mergedId, String keepId) {
        for (SourceConfig source : sources.findAll()) {
            if (!source.links(mergedId)) {
                continue;
            }
            OptimisticRetry.run(() -> sources.findById(source.id())
                    .filter(stored -> stored.links(mergedId))
                    .ifPresent(stored -> sources.save(stored.relinked(mergedId, keepId))));
        }
    }

    private void relinkLikely(String mergedId, String keepId, PlaceTree tree) {
        for (Place found : tree.places()) {
            if (!mergedId.equals(found.possibleDuplicateOf()) || mergedId.equals(found.id())) {
                continue;
            }
            String id = Objects.requireNonNull(found.id(), "a stored place has an id");
            OptimisticRetry.run(() -> places.findById(id)
                    .filter(stored -> mergedId.equals(stored.possibleDuplicateOf()))
                    .ifPresent(stored -> places.update(stored.likely(keepId.equals(id) ? null : keepId))));
        }
    }

    private static String key(PlaceKind kind) {
        return kind.name().toLowerCase(Locale.ROOT);
    }
}
