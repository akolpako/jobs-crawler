package io.github.akolpako.jobscrawler.application.place;

import io.github.akolpako.jobscrawler.application.port.in.place.NewPlace;
import io.github.akolpako.jobscrawler.domain.place.KnownRegion;
import io.github.akolpako.jobscrawler.domain.place.Place;
import io.github.akolpako.jobscrawler.domain.place.PlaceKind;
import io.github.akolpako.jobscrawler.domain.place.PlaceStep;
import io.github.akolpako.jobscrawler.domain.place.PlaceTree;
import io.github.akolpako.jobscrawler.domain.place.Town;
import java.util.ArrayList;
import java.util.List;
import org.jspecify.annotations.Nullable;

/** The paths that store what a search found, from the country down, and what they store above it. */
final class FoundPaths {

    private FoundPaths() {}

    static List<PlaceStep> country(String code) {
        return List.of(PlaceStep.country(code));
    }

    static List<PlaceStep> region(KnownRegion region, String name) {
        return List.of(PlaceStep.country(region.country()), PlaceStep.region(region.code(), name));
    }

    static List<PlaceStep> city(Town town, @Nullable KnownRegion region) {
        if (region == null) {
            return List.of(PlaceStep.country(town.country()), PlaceStep.city(town.name()));
        }
        return List.of(
                PlaceStep.country(town.country()),
                PlaceStep.region(region.code(), PlaceDirectory.nameOf(region)),
                PlaceStep.city(town.name()));
    }

    /** The country and the region that are not stored yet, from the country down. */
    static List<NewPlace> adds(PlaceTree tree, String country, @Nullable KnownRegion region) {
        List<NewPlace> adds = new ArrayList<>();
        if (tree.countryByCode(country).isEmpty()) {
            adds.add(new NewPlace(PlaceKind.COUNTRY, Place.countryName(country), country));
        }
        if (region != null && tree.byCode(PlaceKind.REGION, region.code()).isEmpty()) {
            adds.add(new NewPlace(PlaceKind.REGION, PlaceDirectory.nameOf(region), region.code()));
        }
        return adds;
    }
}
