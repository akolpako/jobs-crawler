package io.github.akolpako.jobscrawler.adapter.out.source.hhru;

import io.github.akolpako.jobscrawler.domain.place.CountryNames;
import io.github.akolpako.jobscrawler.domain.place.KnownRegion;
import io.github.akolpako.jobscrawler.domain.place.PlaceKey;
import io.github.akolpako.jobscrawler.domain.place.Regions;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * Russia and its regions by the numbers the site's search gives them ({@code area}), found regardless of case by any
 * name {@link Regions} knows for them in the languages of the server and by the names listed here: how the site
 * writes them, and how users do. A region the table lacks cannot be searched; adding it is one line with its number.
 */
final class SiteRegions {

    static final int RUSSIA = 113;

    private static final String RUSSIA_CODE = "RU";

    private static final List<Region> ALL = List.of(
            new Region(1, "RU-MOW", "Город Москва", "г. Москва", "Moscow City"),
            new Region(2, "RU-SPE", "St Petersburg", "St. Petersburg", "СПб", "Питер", "г. Санкт-Петербург"),
            new Region(1146, "RU-KYA", "Krasnoyarsk Territory"),
            new Region(1202, "RU-NVS", "Novosibirsk Oblast", "Novosibirsk Region", "Новосибирская обл."),
            new Region(1261, "RU-SVE", "Sverdlovsk Oblast", "Sverdlovsk Region", "Свердловская обл."),
            new Region(1347, "RU-BA", "Республика Башкортостан", "Republic of Bashkortostan", "Башкирия"),
            new Region(
                    1368,
                    "RU-KHM",
                    "Ханты-Мансийский АО - Югра",
                    "Ханты-Мансийский АО",
                    "Ханты-Мансийский автономный округ",
                    "ХМАО",
                    "ХМАО-Югра",
                    "Khanty-Mansi Autonomous Okrug"),
            new Region(1384, "RU-CHE", "Chelyabinsk Oblast", "Chelyabinsk Region", "Челябинская обл."),
            new Region(1438, "RU-KDA", "Krasnodar Territory"),
            new Region(1530, "RU-ROS", "Rostov Oblast", "Rostov Region", "Ростовская обл."),
            new Region(1586, "RU-SAM", "Samara Oblast", "Samara Region", "Самарская обл."),
            new Region(1624, "RU-TA", "Республика Татарстан", "Republic of Tatarstan"),
            new Region(1646, "RU-UD", "Удмуртская Республика", "Udmurtia", "Udmurt Republic"),
            new Region(1679, "RU-NIZ", "Nizhny Novgorod Oblast", "Nizhny Novgorod Region", "Нижегородская обл."),
            new Region(1716, "RU-VLA", "Vladimir Oblast", "Vladimir Region", "Владимирская обл."),
            new Region(1817, "RU-BEL", "Belgorod Oblast", "Belgorod Region", "Белгородская обл."),
            new Region(1948, "RU-PRI", "Primorye", "Primorsky Territory", "Приморье"),
            new Region(1975, "RU-KHA", "Khabarovsk Territory"),
            new Region(2019, "RU-MOS", "Moscow Oblast", "Moscow Region", "Московская обл.", "Подмосковье"));

    /** {@link Regions} drops the kind of region from French names, which leaves the region the name of its city. */
    private static final Map<String, Integer> SHARED_NAMES = Map.of("Moscou", 1);

    private static final Map<String, Integer> BY_KEY = byKey();

    private SiteRegions() {}

    /** The site's number of Russia or the region named {@code name}; empty when the table has neither. */
    static Optional<Integer> numberOf(String name) {
        return CountryNames.codeOf(name).filter(RUSSIA_CODE::equals).isPresent()
                ? Optional.of(RUSSIA)
                : PlaceKey.of(name).map(BY_KEY::get);
    }

    private static Map<String, Integer> byKey() {
        Map<String, Integer> keys = new HashMap<>();
        SHARED_NAMES.forEach((name, number) -> put(keys, name, number));
        for (Region region : ALL) {
            Regions.byCode(region.code())
                    .map(KnownRegion::names)
                    .orElseThrow(() -> new IllegalStateException(region.code()))
                    .stream()
                    .filter(name -> !SHARED_NAMES.containsKey(name))
                    .forEach(name -> put(keys, name, region.number()));
            region.otherNames().forEach(name -> put(keys, name, region.number()));
        }
        return Map.copyOf(keys);
    }

    private static void put(Map<String, Integer> keys, String name, int number) {
        PlaceKey.of(name).ifPresent(key -> {
            Integer before = keys.putIfAbsent(key, number);
            if (before != null && before != number) {
                throw new IllegalStateException("'" + name + "' names regions " + before + " and " + number);
            }
        });
    }

    /** @param code the ISO 3166-2 code, by which {@link Regions} gives the names */
    private record Region(int number, String code, List<String> otherNames) {

        Region(int number, String code, String... otherNames) {
            this(number, code, List.of(otherNames));
        }
    }
}
