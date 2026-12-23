package io.github.akolpako.jobscrawler.application.place;

import io.github.akolpako.jobscrawler.domain.place.KnownRegion;
import io.github.akolpako.jobscrawler.domain.place.PlaceStep;
import io.github.akolpako.jobscrawler.domain.place.Town;
import java.util.List;
import org.jspecify.annotations.Nullable;

/** A town or a region of the server's directory, stored or not. */
sealed interface DirectoryPlace {

    /** The name it is stored under. */
    String name();

    /** The path that stores it, from the country down. */
    List<PlaceStep> path();

    /** @param region the region it stands in; {@code null} when the directory does not know it */
    record OfTown(Town town, @Nullable KnownRegion region) implements DirectoryPlace {

        @Override
        public String name() {
            return town.name();
        }

        @Override
        public List<PlaceStep> path() {
            return FoundPaths.city(town, region);
        }
    }

    record OfRegion(KnownRegion region) implements DirectoryPlace {

        @Override
        public String name() {
            return PlaceDirectory.nameOf(region);
        }

        @Override
        public List<PlaceStep> path() {
            return FoundPaths.region(region, name());
        }
    }
}
