package io.github.akolpako.jobscrawler.domain.place;

import java.util.Arrays;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

/**
 * The country a spelling of the sites names at its end: {@code Rüti, Zurich, Switzerland} and
 * {@code Zollikofen, Schweiz} are in {@code CH}. A country is known by its name in any language Java knows; a name
 * two countries share in different languages goes to the one whose English name it is, or to the first. A few names
 * Java does not know are recognised too ({@code Russian Federation}), but not offered by a search. A bare
 * code is no name: {@code AG} after a town is a canton, not Antigua.
 */
public final class CountryNames {

    private static final Pattern PLACES = Pattern.compile(";");
    private static final Pattern PARTS = Pattern.compile(",");

    private CountryNames() {}

    /** The ISO 3166 code of the country named exactly by {@code name}, in any language. */
    public static Optional<String> codeOf(String name) {
        return PlaceKey.of(name)
                .flatMap(key -> Optional.ofNullable(Names.BY_KEY.get(key))
                        .map(Named::code)
                        .or(() -> Optional.ofNullable(Names.OTHER_NAMES.get(key))));
    }

    /**
     * The countries the last part of each place of {@code spelling} names; empty when no part names a country.
     * Places are split by {@code ;}, parts by {@code ,}.
     */
    public static Set<String> namedIn(String spelling) {
        Set<String> codes = new LinkedHashSet<>();
        for (String place : PLACES.split(spelling)) {
            String[] parts = PARTS.split(place);
            codeOf(parts[parts.length - 1]).ifPresent(codes::add);
        }
        return codes;
    }

    /**
     * The countries one of whose names in any language starts with the key {@code prefix}, by code, each with the
     * name that matched: the English one when it does.
     */
    public static Map<String, String> startingWith(String prefix) {
        Map<String, String> found = new LinkedHashMap<>();
        Names.BY_KEY.forEach((key, named) -> {
            if (key.startsWith(prefix)) {
                found.merge(named.code(), named.name(), (one, other) -> preferred(named.code(), one, other));
            }
        });
        return found;
    }

    private static String preferred(String code, String one, String other) {
        String english = Locale.of("", code).getDisplayCountry(Locale.ENGLISH);
        if (other.equals(english)) {
            return other;
        }
        return one.equals(english) || one.length() <= other.length() ? one : other;
    }

    /** Built on first use: every country in every language takes a few milliseconds. */
    private static final class Names {

        private static final Map<String, Named> BY_KEY = build();
        private static final Map<String, String> OTHER_NAMES =
                byKeyOf(Map.of("Russian Federation", "RU", "Российская Федерация", "RU", "РФ", "RU"));

        private static Map<String, String> byKeyOf(Map<String, String> codes) {
            return codes.entrySet().stream()
                    .collect(Collectors.toUnmodifiableMap(
                            name -> PlaceKey.of(name.getKey()).orElseThrow(), Map.Entry::getValue));
        }

        private static Map<String, Named> build() {
            Map<String, Named> byKey = new HashMap<>();
            String[] codes = Locale.getISOCountries();
            add(byKey, codes, Locale.ENGLISH);
            Arrays.stream(Locale.getAvailableLocales())
                    .map(Locale::getLanguage)
                    .filter(language -> !language.isEmpty())
                    .distinct()
                    .sorted()
                    .forEach(language -> add(byKey, codes, Locale.of(language)));
            return Map.copyOf(byKey);
        }

        private static void add(Map<String, Named> byKey, String[] codes, Locale language) {
            for (String code : codes) {
                String name = Locale.of("", code).getDisplayCountry(language);
                if (!name.equalsIgnoreCase(code)) {
                    PlaceKey.of(name).ifPresent(key -> byKey.putIfAbsent(key, new Named(code, name)));
                }
            }
        }
    }

    /** A country by one of its names, as Java spells it in the first language that has it. */
    private record Named(String code, String name) {}
}
