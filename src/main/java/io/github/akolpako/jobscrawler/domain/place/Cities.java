package io.github.akolpako.jobscrawler.domain.place;

import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;
import org.jspecify.annotations.Nullable;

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

    /**
     * The cities of any country one of whose names has the key {@code key}, larger first, sections of cities
     * included. Unlike {@link #named} it also knows them by their names in the scripts of other countries: the
     * Ukrainian {@code Донецк} is found beside the Russian one.
     */
    public static List<Town> namesakes(String key) {
        String[] keys = Loaded.KEYS;
        Set<Town> found = new LinkedHashSet<>(Detailed.IN_OTHER_SCRIPTS.getOrDefault(key, List.of()));
        for (int i = firstNotBefore(keys, key); i < keys.length && keys[i].equals(key); i++) {
            found.add(Loaded.TOWNS.get(Loaded.OWNERS[i]));
        }
        return found.stream()
                .sorted(Comparator.comparingLong(Town::population).reversed())
                .toList();
    }

    /** Whether a city is a section of another one ({@code Oerlikon} of {@code Zürich}). */
    public static boolean isSection(Town city) {
        return Detailed.SECTIONS.contains(city.id());
    }

    private static InputStream open() {
        return Objects.requireNonNull(Cities.class.getResourceAsStream(RESOURCE), RESOURCE + " is in the jar");
    }

    /**
     * Read apart from the cities and on its own first use, about a second more: only the recognition of spellings
     * needs it. Of the names in other scripts it keeps those that a city is found by too.
     */
    private static final class Detailed {

        private static final Set<String> SECTIONS = new HashSet<>();
        private static final Map<String, List<Town>> IN_OTHER_SCRIPTS = new HashMap<>();

        static {
            Map<String, Town> byId =
                    Loaded.TOWNS.stream().collect(Collectors.toMap(Town::id, town -> town, (one, other) -> one));
            try (InputStream in = open()) {
                GeoNamesTowns.readDetails(in, details -> add(details, byId.get(details.id())));
            } catch (IOException e) {
                throw new UncheckedIOException(e);
            }
        }

        private static void add(GeoNamesTowns.Details details, @Nullable Town town) {
            if (town == null) {
                return;
            }
            if (details.section()) {
                SECTIONS.add(details.id());
            }
            details.inOtherScripts().stream()
                    .flatMap(name -> PlaceKey.of(name).stream())
                    .distinct()
                    .filter(key -> Arrays.binarySearch(Loaded.KEYS, key) >= 0)
                    .forEach(key -> IN_OTHER_SCRIPTS
                            .computeIfAbsent(key, any -> new ArrayList<>())
                            .add(town));
        }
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
            try (InputStream in = open()) {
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
