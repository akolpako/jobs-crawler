package io.github.akolpako.jobscrawler.adapter.out.source.tecnoempleo;

import io.github.akolpako.jobscrawler.domain.place.KnownRegion;
import io.github.akolpako.jobscrawler.domain.place.PlaceKey;
import io.github.akolpako.jobscrawler.domain.place.Regions;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * The provinces of Spain by the numbers the site's search form gives them ({@code pr}), found by any of their names
 * regardless of case and accents: the site's own, the Spanish and the local one, the English one, the name of the
 * capital as the towns of Spain spell it, and the names of the regions that are one province.
 */
final class Provinces {

    private static final List<Province> ALL = List.of(
            new Province(231, "A Coruña", "La Coruña", "Corunna"),
            new Province(232, "Álava", "Araba", "Gasteiz / Vitoria", "Vitoria-Gasteiz", "Vitoria"),
            new Province(233, "Albacete"),
            new Province(234, "Alicante", "Alacant"),
            new Province(235, "Almería"),
            new Province(236, "Asturias", "Oviedo"),
            new Province(237, "Ávila"),
            new Province(238, "Badajoz"),
            new Province(239, "Baleares", "Illes Balears", "Islas Baleares", "Balearic Islands", "Palma"),
            new Province(240, "Barcelona"),
            new Province(241, "Bizkaia", "Vizcaya", "Biscay", "Bilbao"),
            new Province(242, "Burgos"),
            new Province(243, "Cáceres"),
            new Province(244, "Cádiz"),
            new Province(245, "Cantabria", "Santander"),
            new Province(246, "Castellón", "Castelló", "Castelló de la Plana", "Castellón de la Plana"),
            new Province(247, "Ceuta"),
            new Province(248, "Ciudad Real"),
            new Province(249, "Córdoba"),
            new Province(250, "Cuenca"),
            new Province(251, "Gipuzkoa", "Guipúzcoa", "Donostia / San Sebastián", "San Sebastián", "Donostia"),
            new Province(252, "Girona", "Gerona"),
            new Province(253, "Granada"),
            new Province(254, "Guadalajara"),
            new Province(255, "Huelva"),
            new Province(256, "Huesca"),
            new Province(257, "Jaén"),
            new Province(258, "La Rioja", "Logroño"),
            new Province(259, "Las Palmas", "Las Palmas de Gran Canaria"),
            new Province(260, "León"),
            new Province(261, "Lugo"),
            new Province(262, "Lleida", "Lérida"),
            new Province(263, "Madrid"),
            new Province(264, "Málaga"),
            new Province(265, "Melilla"),
            new Province(266, "Murcia"),
            new Province(267, "Navarra", "Nafarroa", "Navarre", "Pamplona", "Iruña"),
            new Province(268, "Ourense", "Orense"),
            new Province(269, "Palencia"),
            new Province(270, "Pontevedra"),
            new Province(271, "Salamanca"),
            new Province(272, "Sta. Cruz de Tenerife", "Santa Cruz de Tenerife", "Tenerife"),
            new Province(273, "Segovia"),
            new Province(274, "Sevilla", "Seville"),
            new Province(275, "Soria"),
            new Province(276, "Tarragona"),
            new Province(277, "Teruel"),
            new Province(278, "Toledo"),
            new Province(279, "Valencia", "València"),
            new Province(280, "Valladolid"),
            new Province(281, "Zamora"),
            new Province(282, "Zaragoza", "Saragossa"));

    /** The autonomous communities of one province, by their codes, and the number of that province. */
    private static final Map<String, Integer> REGIONS_OF_ONE_PROVINCE =
            Map.of("ES-AS", 236, "ES-CB", 245, "ES-IB", 239, "ES-MC", 266, "ES-MD", 263, "ES-NC", 267, "ES-RI", 258);

    private static final Map<String, Integer> BY_KEY = byKey();

    private Provinces() {}

    /** The site's number of the province named {@code name}; empty when no province is named so. */
    static Optional<Integer> codeOf(String name) {
        return PlaceKey.of(name).map(BY_KEY::get);
    }

    /** The province numbers the site's search form offers. */
    static List<Integer> codes() {
        return ALL.stream().map(Province::code).toList();
    }

    private static Map<String, Integer> byKey() {
        Map<String, Integer> keys = new HashMap<>();
        for (Province province : ALL) {
            province.names().forEach(name -> put(keys, name, province.code()));
        }
        REGIONS_OF_ONE_PROVINCE.forEach((region, code) -> {
            Regions.byCode(region)
                    .map(KnownRegion::names)
                    .orElseThrow(() -> new IllegalStateException(region))
                    .forEach(name -> put(keys, name, code));
        });
        return Map.copyOf(keys);
    }

    private static void put(Map<String, Integer> keys, String name, int code) {
        PlaceKey.of(name).ifPresent(key -> {
            Integer before = keys.putIfAbsent(key, code);
            if (before != null && before != code) {
                throw new IllegalStateException("'" + name + "' names provinces " + before + " and " + code);
            }
        });
    }

    private record Province(int code, List<String> names) {

        Province(int code, String... names) {
            this(code, List.of(names));
        }
    }
}
