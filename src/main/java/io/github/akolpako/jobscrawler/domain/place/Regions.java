package io.github.akolpako.jobscrawler.domain.place;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.TreeSet;
import java.util.function.Predicate;
import java.util.regex.Pattern;
import javax.xml.stream.XMLInputFactory;
import javax.xml.stream.XMLStreamConstants;
import javax.xml.stream.XMLStreamException;
import javax.xml.stream.XMLStreamReader;

/**
 * The first-level regions of every country, from Unicode CLDR: their ISO 3166-2 codes and their names in English,
 * German and French, and in the language of a few countries for that country's regions. A code missing here is no
 * region. GeoNames numbers the regions of most countries its own way ({@code DE.01}); {@link #ofAdmin1} finds the ISO
 * region of such a number by its name.
 */
public final class Regions {

    private static final String CLDR = "/places/cldr/";
    private static final String ADMIN1_FILE = "/places/geonames/admin1CodesASCII.txt";
    private static final List<String> LANGUAGES = List.of("en", "de", "fr");
    /**
     * Languages read only for the regions of their countries: names in them would make the regions of other countries
     * alike and their GeoNames numbers ambiguous.
     */
    private static final Map<String, Set<String>> COUNTRY_LANGUAGES = Map.of("es", Set.of("ES"), "ru", Set.of("RU"));
    /** Countries whose GeoNames region numbers are their ISO 3166-2 codes. */
    private static final Set<String> ISO_ADMIN1 = Set.of("CH", "US", "GB", "LI", "BE", "ME");
    /**
     * GeoNames numbers whose names lead to no region or to the wrong one: CLDR and GeoNames spell many Russian regions
     * differently, and {@code Moscow Oblast} reads like the city of Moscow.
     */
    private static final Map<String, String> NUMBERED_APART = Map.ofEntries(
            Map.entry("RU.01", "RU-AD"),
            Map.entry("RU.03", "RU-AL"),
            Map.entry("RU.12", "RU-CE"),
            Map.entry("RU.19", "RU-IN"),
            Map.entry("RU.24", "RU-KL"),
            Map.entry("RU.27", "RU-KC"),
            Map.entry("RU.29", "RU-KEM"),
            Map.entry("RU.31", "RU-KK"),
            Map.entry("RU.45", "RU-ME"),
            Map.entry("RU.46", "RU-MO"),
            Map.entry("RU.47", "RU-MOS"),
            Map.entry("RU.51", "RU-NIZ"),
            Map.entry("RU.66", "RU-SPE"),
            Map.entry("RU.79", "RU-TY"),
            Map.entry("RU.87", "RU-YAN"),
            Map.entry("RU.93", "RU-ZAB"));
    /** CLDR marks some names with a footnote in superscript digits: {@code La Rioja²}. */
    private static final Pattern FOOTNOTE = Pattern.compile("[\u00B9\u00B2\u00B3\u2070-\u2079]+");

    /** French names start with the kind of region in lower case: {@code canton de Genève}, {@code province d’Anvers}. */
    private static final Pattern FRENCH_KIND = Pattern.compile("^(?:\\p{Ll}+\\s+)+(?:[dl][’']\\s*)?");

    private static final Pattern TAB = Pattern.compile("\t");

    private Regions() {}

    public static Optional<KnownRegion> byCode(String code) {
        return Optional.ofNullable(Loaded.BY_CODE.get(code.strip().toUpperCase(Locale.ROOT)));
    }

    public static boolean exists(String code) {
        return byCode(code).isPresent();
    }

    /** The regions of a country by their codes. */
    public static List<KnownRegion> of(String country) {
        return Loaded.BY_COUNTRY.getOrDefault(country, List.of());
    }

    /** Every region one of whose names starts with the key {@code prefix} ({@link PlaceKey}). */
    public static List<KnownRegion> startingWith(String prefix) {
        return Loaded.BY_CODE.values().stream()
                .filter(region -> Names.startingWith(region.names(), prefix).isPresent())
                .toList();
    }

    /**
     * The ISO 3166-2 code of the region GeoNames numbers {@code admin1} in {@code country}: the number itself where
     * GeoNames uses ISO codes, a number of the table of exceptions, otherwise the one region of the country named like
     * it.
     *
     * @return empty when no region or several match
     */
    public static Optional<String> ofAdmin1(String country, String admin1) {
        if (admin1.isBlank()) {
            return Optional.empty();
        }
        if (ISO_ADMIN1.contains(country)) {
            return byCode(country + "-" + admin1).map(KnownRegion::code);
        }
        String number = country + "." + admin1;
        return Optional.ofNullable(NUMBERED_APART.getOrDefault(number, Loaded.ADMIN1.get(number)));
    }

    private static final class Loaded {

        private static final Map<String, KnownRegion> BY_CODE = load();
        private static final Map<String, List<KnownRegion>> BY_COUNTRY = byCountry(BY_CODE.values());
        private static final Map<String, String> ADMIN1 = admin1();

        private static Map<String, KnownRegion> load() {
            Map<String, String> firstLevel = firstLevel();
            Map<String, Set<String>> names = new LinkedHashMap<>();
            Map<String, String> english = new HashMap<>();
            List<String> languages = new ArrayList<>(LANGUAGES);
            languages.addAll(new TreeSet<>(COUNTRY_LANGUAGES.keySet()));
            for (String language : languages) {
                Set<String> countries = COUNTRY_LANGUAGES.get(language);
                read(CLDR + language + ".xml", "subdivision", (type, text) -> {
                    String code = firstLevel.get(type);
                    if (code == null
                            || text.isBlank()
                            || (countries != null && !countries.contains(code.substring(0, 2)))) {
                        return;
                    }
                    String name = FOOTNOTE.matcher(
                                    "fr".equals(language)
                                            ? FRENCH_KIND.matcher(text).replaceFirst("")
                                            : text)
                            .replaceAll("");
                    names.computeIfAbsent(type, any -> new LinkedHashSet<>()).add(name.strip());
                    if ("en".equals(language)) {
                        english.put(type, name.strip());
                    }
                });
            }
            Map<String, KnownRegion> regions = new LinkedHashMap<>();
            names.forEach((type, all) -> {
                String code = Objects.requireNonNull(firstLevel.get(type), type);
                String name = english.getOrDefault(type, all.iterator().next());
                regions.put(code, new KnownRegion(code, name, new ArrayList<>(all)));
            });
            return Map.copyOf(regions);
        }

        /** The CLDR ids of the first-level regions ({@code chzh}) with their ISO codes ({@code CH-ZH}). */
        private static Map<String, String> firstLevel() {
            Map<String, String> codes = new HashMap<>();
            read(CLDR + "subdivisions.xml", "subgroup", (type, contains) -> {
                if (type.length() != 2 || contains.isBlank()) {
                    return;
                }
                for (String id : contains.strip().split("\\s+")) {
                    codes.put(id, type + "-" + id.substring(2).toUpperCase(Locale.ROOT));
                }
            });
            return codes;
        }

        private static Map<String, List<KnownRegion>> byCountry(Collection<KnownRegion> regions) {
            Map<String, List<KnownRegion>> byCountry = new HashMap<>();
            regions.stream()
                    .sorted((a, b) -> a.code().compareTo(b.code()))
                    .forEach(region -> byCountry
                            .computeIfAbsent(region.country(), any -> new ArrayList<>())
                            .add(region));
            Map<String, List<KnownRegion>> copy = new HashMap<>();
            byCountry.forEach((country, list) -> copy.put(country, List.copyOf(list)));
            return Map.copyOf(copy);
        }

        private static Map<String, String> admin1() {
            Map<String, String> codes = new HashMap<>();
            try (BufferedReader reader = reader(ADMIN1_FILE)) {
                String line;
                while ((line = reader.readLine()) != null) {
                    String[] columns = TAB.split(line, -1);
                    if (columns.length < 3 || columns[0].length() < 4) {
                        continue;
                    }
                    String country = columns[0].substring(0, 2);
                    Set<String> keys = new LinkedHashSet<>();
                    PlaceKey.of(columns[1]).ifPresent(keys::add);
                    PlaceKey.of(columns[2]).ifPresent(keys::add);
                    matching(country, keys).ifPresent(code -> codes.put(columns[0], code));
                }
            } catch (IOException e) {
                throw new UncheckedIOException(e);
            }
            return Map.copyOf(codes);
        }

        /** The one region of the country named alike: by the same key, by words, then by a similar name. */
        private static Optional<String> matching(String country, Set<String> keys) {
            List<KnownRegion> regions = BY_COUNTRY.getOrDefault(country, List.of());
            List<Predicate<String>> tiers = List.of(
                    keys::contains,
                    key -> keys.stream().anyMatch(other -> containsWords(key, other) || containsWords(other, key)),
                    key -> keys.stream().anyMatch(other -> SimilarNames.similar(key, other)));
            for (Predicate<String> tier : tiers) {
                List<KnownRegion> found = regions.stream()
                        .filter(region -> region.names().stream()
                                .flatMap(name -> PlaceKey.of(name).stream())
                                .anyMatch(tier))
                        .toList();
                if (found.size() == 1) {
                    return Optional.of(found.getFirst().code());
                }
                if (found.size() > 1) {
                    return Optional.empty();
                }
            }
            return Optional.empty();
        }

        private static boolean containsWords(String key, String part) {
            return (" " + key + " ").contains(" " + part + " ");
        }

        private static void read(String resource, String element, ElementText handler) {
            XMLInputFactory factory = XMLInputFactory.newFactory();
            factory.setProperty(XMLInputFactory.SUPPORT_DTD, false);
            factory.setProperty(XMLInputFactory.IS_SUPPORTING_EXTERNAL_ENTITIES, false);
            try (InputStream in = stream(resource)) {
                XMLStreamReader xml = factory.createXMLStreamReader(in, StandardCharsets.UTF_8.name());
                while (xml.hasNext()) {
                    if (xml.next() == XMLStreamConstants.START_ELEMENT && element.equals(xml.getLocalName())) {
                        String type = Objects.requireNonNullElse(xml.getAttributeValue(null, "type"), "");
                        String contains = xml.getAttributeValue(null, "contains");
                        handler.take(type, contains != null ? contains : xml.getElementText());
                    }
                }
                xml.close();
            } catch (IOException e) {
                throw new UncheckedIOException(e);
            } catch (XMLStreamException e) {
                throw new IllegalStateException("Cannot read " + resource, e);
            }
        }

        private static BufferedReader reader(String resource) {
            return new BufferedReader(new InputStreamReader(stream(resource), StandardCharsets.UTF_8));
        }

        private static InputStream stream(String resource) {
            return Objects.requireNonNull(Regions.class.getResourceAsStream(resource), resource + " is in the jar");
        }
    }

    @FunctionalInterface
    private interface ElementText {
        void take(String type, String text);
    }
}
