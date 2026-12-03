package io.github.akolpako.jobscrawler.application.place;

import io.github.akolpako.jobscrawler.domain.config.SourceConfig;
import io.github.akolpako.jobscrawler.domain.place.AliasState.AliasKind;
import io.github.akolpako.jobscrawler.domain.place.Place;
import io.github.akolpako.jobscrawler.domain.place.PlaceAlias;
import io.github.akolpako.jobscrawler.domain.place.PlaceHolds;
import io.github.akolpako.jobscrawler.domain.place.PlaceKind;
import io.github.akolpako.jobscrawler.domain.place.PlaceTree;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import org.jspecify.annotations.Nullable;

/**
 * What holds each place, read once for one call: its vacancies, its spellings, the places in it and the locations
 * of sources linked to it. A city and the region of its name are one line and are deleted together, so what holds
 * either holds both.
 */
final class PlaceHolders {

    private final PlaceTree tree;
    private final Map<String, Long> vacancies;
    private final Set<String> spelled;
    private final List<SourceConfig> sources;
    private final SourceNames names;

    private PlaceHolders(
            PlaceTree tree,
            Map<String, Long> vacancies,
            Set<String> spelled,
            List<SourceConfig> sources,
            SourceNames names) {
        this.tree = tree;
        this.vacancies = vacancies;
        this.spelled = spelled;
        this.sources = sources;
        this.names = names;
    }

    static PlaceHolders read(PlaceStores stores, SourceNames names) {
        Set<String> spelled = new HashSet<>();
        for (PlaceAlias alias : stores.places().findAliasesByKind(Set.of(AliasKind.RESOLVED))) {
            spelled.addAll(alias.state().placeIds());
        }
        return new PlaceHolders(
                new PlaceTree(stores.places().findAll(), List.of()),
                stores.vacancies().countByPlace(),
                spelled,
                stores.sources().findAll(),
                names);
    }

    PlaceTree tree() {
        return tree;
    }

    /** What holds the place, and the region of its name for a city. */
    PlaceHolds of(Place place) {
        Optional<Place> region = regionOf(place);
        PlaceHolds own = alone(place, null);
        return region.map(found -> own.and(alone(found, place))).orElse(own);
    }

    /** The region a city is named like, which goes with it. */
    Optional<Place> regionOf(Place city) {
        String parentId = city.parentId();
        if (city.kind() != PlaceKind.CITY || parentId == null) {
            return Optional.empty();
        }
        return tree.byId(parentId)
                .filter(parent ->
                        parent.kind() == PlaceKind.REGION && parent.nameKey().equals(city.nameKey()));
    }

    /** What holds {@code place} by itself; {@code besides} is a place in it that does not count. */
    private PlaceHolds alone(Place place, @Nullable Place besides) {
        String id = Objects.requireNonNull(place.id(), "a stored place has an id");
        boolean inside = tree.children(place).stream()
                .anyMatch(child -> besides == null || !Objects.equals(child.id(), besides.id()));
        List<String> linking = sources.stream()
                .filter(source -> source.links(id))
                .map(source -> names.of(source.id()))
                .toList();
        return new PlaceHolds(vacancies.getOrDefault(id, 0L) > 0, spelled.contains(id), inside, linking);
    }
}
