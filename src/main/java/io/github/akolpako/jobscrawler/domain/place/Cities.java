package io.github.akolpako.jobscrawler.domain.place;

import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;

/**
 * The cities of the world from 5000 people up ({@code cities5000} of GeoNames), found by the beginning of any of
 * their names. A smaller town is found only in the file of its country, once the server has downloaded it. Read on
 * first use: some 70 000 cities take about a second.
 */
public final class Cities {

    private static final String RESOURCE = "/places/geonames/cities5000.zip";
    private static final int BATCH = 10_000;

    private Cities() {}

    /** The cities one of whose names starts with the key {@code prefix}, except those of {@code skipped} countries. */
    public static List<Town> startingWith(String prefix, Collection<String> skipped) {
        Set<Town> found = new LinkedHashSet<>();
        String[] keys = Loaded.KEYS;
        for (int i = firstNotBefore(keys, prefix); i < keys.length && keys[i].startsWith(prefix); i++) {
            Town town = Loaded.TOWNS.get(Loaded.OWNERS[i]);
            if (!skipped.contains(town.country())) {
                found.add(town);
            }
        }
        return List.copyOf(found);
    }

    /** The index of the first key that does not sort before {@code key}: keys repeat, a binary search may land in a run. */
    private static int firstNotBefore(String[] keys, String key) {
        int low = 0;
        int high = keys.length;
        while (low < high) {
            int middle = (low + high) >>> 1;
            if (keys[middle].compareTo(key) < 0) {
                low = middle + 1;
            } else {
                high = middle;
            }
        }
        return low;
    }

    /** The cities of {@code country} one of whose names has the key {@code key}, larger first. */
    public static List<Town> named(String country, String key) {
        return startingWith(key, Set.of()).stream()
                .filter(town -> town.country().equals(country) && town.keys().contains(key))
                .sorted(Comparator.comparingLong(Town::population).reversed())
                .toList();
    }

    /**
     * The city of the region named like it ({@code Luzern} in {@code CH-LU}, known there as {@code Lucerne}), the
     * largest when several are.
     */
    public static Optional<Town> namesake(KnownRegion region) {
        return Optional.ofNullable(Loaded.NAMESAKES.get(region.code()));
    }

    private static final class Loaded {

        private static final List<Town> TOWNS = load();
        private static final String[] KEYS;
        private static final int[] OWNERS;
        private static final Map<String, Town> NAMESAKES = namesakes();

        static {
            List<Map.Entry<String, Integer>> entries = new ArrayList<>();
            for (int i = 0; i < TOWNS.size(); i++) {
                for (String key : TOWNS.get(i).keys()) {
                    entries.add(Map.entry(key, i));
                }
            }
            entries.sort(Map.Entry.comparingByKey());
            KEYS = entries.stream().map(Map.Entry::getKey).toArray(String[]::new);
            OWNERS = entries.stream().mapToInt(Map.Entry::getValue).toArray();
        }

        private static List<Town> load() {
            List<Town> towns = new ArrayList<>();
            try (InputStream in =
                    Objects.requireNonNull(Cities.class.getResourceAsStream(RESOURCE), RESOURCE + " is in the jar")) {
                GeoNamesTowns.read(in, BATCH, towns::addAll);
            } catch (IOException e) {
                throw new UncheckedIOException(e);
            }
            return List.copyOf(towns);
        }

        private static Map<String, Town> namesakes() {
            Map<String, Town> namesakes = new HashMap<>();
            for (Town town : TOWNS) {
                String code = town.region();
                if (code == null) {
                    continue;
                }
                Optional<KnownRegion> region = Regions.byCode(code);
                if (region.isEmpty()
                        || town.keys().stream()
                                .noneMatch(key -> Names.named(region.get().names(), key))) {
                    continue;
                }
                namesakes.merge(code, town, (one, other) -> one.population() >= other.population() ? one : other);
            }
            return Map.copyOf(namesakes);
        }
    }
}
