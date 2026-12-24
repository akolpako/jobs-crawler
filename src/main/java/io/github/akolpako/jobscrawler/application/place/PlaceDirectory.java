package io.github.akolpako.jobscrawler.application.place;

import io.github.akolpako.jobscrawler.application.port.out.place.TownRepository;
import io.github.akolpako.jobscrawler.domain.place.Cities;
import io.github.akolpako.jobscrawler.domain.place.KnownRegion;
import io.github.akolpako.jobscrawler.domain.place.PlaceKey;
import io.github.akolpako.jobscrawler.domain.place.Town;
import io.github.akolpako.jobscrawler.domain.place.TownFile;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;
import org.jspecify.annotations.Nullable;

/**
 * The towns the server knows: from the downloaded file of a country once it is ready, otherwise the cities of the
 * world from 5000 people up. Read for one call.
 */
final class PlaceDirectory {

    /** Towns of downloaded files read for one search; a search that finds more shows only the first ones anyway. */
    private static final int MOST_TOWNS = 500;

    private final TownRepository towns;
    private final Set<String> ready;

    PlaceDirectory(TownRepository towns) {
        this.towns = towns;
        this.ready = towns.findFiles().stream()
                .filter(file -> file.state() instanceof TownFile.State.Ready)
                .map(TownFile::country)
                .collect(Collectors.toUnmodifiableSet());
    }

    /**
     * The town of {@code country} named {@code key}, in {@code region} when one is given and the town's region is
     * known; the largest of several.
     */
    Optional<Town> town(String country, @Nullable String region, String key) {
        return named(country, key).stream()
                .filter(town -> region == null || town.region() == null || region.equals(town.region()))
                .findFirst();
    }

    /** Whether a town's own name leads back to it: a path names a town, and the largest of its name is taken. */
    boolean foundByItsName(DirectoryPlace place) {
        if (!(place instanceof DirectoryPlace.OfTown of)) {
            return true;
        }
        Town town = of.town();
        return PlaceKey.of(town.name())
                .flatMap(name -> town(town.country(), town.region(), name))
                .filter(named -> !named.id().equals(town.id()))
                .isEmpty();
    }

    /** The towns of {@code country} one of whose names has the key {@code key}, larger first. */
    List<Town> named(String country, String key) {
        return downloaded(country) ? towns.findTownsNamed(country, key) : Cities.named(country, key);
    }

    /** Whether the towns of {@code country} are downloaded, so that no small one is missing. */
    boolean downloaded(String country) {
        return ready.contains(country);
    }

    /** The towns one of whose names starts with the key {@code prefix}. */
    Found startingWith(String prefix) {
        List<Town> found = new ArrayList<>(Cities.startingWith(prefix, ready));
        long beyond = 0;
        if (!ready.isEmpty()) {
            List<Town> downloaded = towns.findTownsStartingWith(ready, prefix, MOST_TOWNS);
            found.addAll(downloaded);
            if (downloaded.size() == MOST_TOWNS) {
                beyond = towns.countTownsStartingWith(ready, prefix) - MOST_TOWNS;
            }
        }
        return new Found(found, beyond);
    }

    /**
     * The name a region gets when it is stored: the name of its city of its name ({@code Luzern}, known in English
     * as {@code Lucerne}), or else its English one.
     */
    static String nameOf(KnownRegion region) {
        return Cities.namesake(region).map(Town::name).orElse(region.name());
    }

    /**
     * @param towns  the towns read
     * @param beyond how many more the downloaded files have
     */
    record Found(List<Town> towns, long beyond) {

        Found {
            Objects.requireNonNull(towns, "towns");
        }
    }
}
