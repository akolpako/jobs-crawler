package io.github.akolpako.jobscrawler.domain.place;

import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.stream.IntStream;
import java.util.stream.Stream;

/**
 * Tells whether a spelling names a country and nothing else, so that a country may be its place:
 * {@code Switzerland (General)} does, {@code Zürich, Switzerland} does not. The words of its {@link PlaceKey} are
 * matched, the longest names first, to the countries, the codes of the countries answered and words that name no
 * place. A word left over may be a town the server does not know, so no list of towns is needed. Another country's
 * code stays such a word: {@code AG} after a town is a canton, not Antigua. Words about how or in how many places one
 * works name no place only beside a country: {@code Various locations} alone stays more than any country.
 */
public final class CountrySpelling {

    private static final Map<String, String> ALIASES = Map.ofEntries(
            Map.entry("usa", "US"),
            Map.entry("us", "US"),
            Map.entry("u s a", "US"),
            Map.entry("u s", "US"),
            Map.entry("united states of america", "US"),
            Map.entry("uk", "GB"),
            Map.entry("great britain", "GB"),
            Map.entry("england", "GB"),
            Map.entry("holland", "NL"),
            Map.entry("czech republic", "CZ"),
            Map.entry("swiss", "CH"),
            Map.entry("uae", "AE"),
            Map.entry("schweizweit", "CH"),
            Map.entry("deutschlandweit", "DE"),
            Map.entry("osterreichweit", "AT"));

    /** Without {@code de}, the code of Germany. */
    private static final Set<String> FILLERS = Set.of("""
            the a an of in and or und oder der die das den dem des im
            le la les l du d et ou en dans il lo i gli della del di e ed o nel el los las y
            whole all entire across within anywhere everywhere ganze ganz gesamte gesamt
            toute tout tutta tutto toda todo
            general remote hybrid home office homeoffice work from only based country
            nationwide bundesweit landesweit
            furstentum principality bundesrepublik""".split("\\s+"));

    /**
     * Words and phrases about how or in how many places one works; none may name a place. A word that is also a
     * town ({@code Fully} in Valais, {@code Varias} in Romania) stands only inside a phrase. {@code city} is no
     * entry: it makes a town of a country's name ({@code Mexico City}).
     */
    static final Set<String> ARRANGEMENTS = keysOf("""
            remotely full partly partial partially optional option flexible possible available working onsite
            teleworking telework telecommute telecommuting agile multiple several various different location locations
            site sites place places cities throughout over wide countrywide nation with
            diverse diversen verschiedene verschiedenen mehrere mehreren standort standorte standorten arbeitsort
            arbeitsorte möglich möglichkeit flexibel flexibles teilweise teils mit arbeiten arbeit mobiles
            telearbeit ortsunabhängig zuhause überall ganzen gesamten
            télétravail distance travail hybride possible possibilité partiel complet plusieurs sites divers
            diverses différents différentes multiples emplacements localisations partout pays domicile avec
            telelavoro remoto da lavoro smart ibrido possibile possibilità diversi varie più sedi località
            tutte con
            teletrabajo trabajo híbrido posible posibilidad varios diversas diversos múltiples ubicación
            ubicaciones localidades país todas
            удалённо удаленно удалённая удаленная удалённый удаленный удалённой удаленной удалёнка удаленка
            дистанционно дистанционная дистанционный дистанционной гибрид гибридный гибридная работа работы
            работать формат возможно возможна возможность несколько разные различные локации локациях локаций
            городах городов офис или и в по всей вся всему стране из дома на дому
            """, """
            fully remote, auch remote, auch möglich, plusieurs lieux, divers lieux, différents lieux,
            tutto il paese, vari luoghi, varias ubicaciones, varias localidades, varias sedes, múltiples sedes,
            diferentes sedes
            """);

    private CountrySpelling() {}

    /** What a spelling says of the countries answered for it. */
    public enum Fit {
        /** It names them, and nothing more when they are the whole answer. */
        NAMED,
        /** It has words that name no country: a town, a region or a word the server does not know. */
        NAMES_MORE,
        /** It names no more than countries, and one of the countries answered is not among them. */
        OTHER_COUNTRY,
        /** It names a country the answer leaves out: {@code Georgia, USA} is not the whole of either. */
        COUNTRY_LEFT_OUT
    }

    /**
     * @param countries  ISO 3166 codes of the countries answered as places of the spelling
     * @param wholeAnswer whether the answer has nothing but those countries; with a place below a country in it too,
     *                    the spelling may have other words
     */
    public static Fit fit(String spelling, Set<String> countries, boolean wholeAnswer) {
        Words words = read(spelling, countries);
        boolean allNamed = words.countries().containsAll(countries);
        if (allNamed && !wholeAnswer) {
            return Fit.NAMED;
        }
        if (words.unknown()) {
            return Fit.NAMES_MORE;
        }
        if (!allNamed) {
            return Fit.OTHER_COUNTRY;
        }
        return countries.containsAll(words.countries()) ? Fit.NAMED : Fit.COUNTRY_LEFT_OUT;
    }

    /**
     * @param words   separated by spaces and line breaks
     * @param phrases separated by commas
     */
    private static Set<String> keysOf(String words, String phrases) {
        return Stream.concat(Arrays.stream(words.split("\\s+")), Arrays.stream(phrases.split(",")))
                .flatMap(entry -> PlaceKey.of(entry).stream())
                .collect(Collectors.toUnmodifiableSet());
    }

    /** How many of the first words are one of the {@link #ARRANGEMENTS}, the longest first; 0 when none is. */
    private static int arrangementAt(List<String> words) {
        return IntStream.iterate(words.size(), length -> length > 0, length -> length - 1)
                .filter(length -> ARRANGEMENTS.contains(String.join(" ", words.subList(0, length))))
                .findFirst()
                .orElse(0);
    }

    private static Words read(String spelling, Set<String> answered) {
        List<String> words =
                PlaceKey.of(spelling).map(key -> Arrays.asList(key.split(" "))).orElse(List.of());
        Set<String> named = new HashSet<>();
        boolean unknown = false;
        boolean arrangement = false;
        int start = 0;
        while (start < words.size()) {
            int end = words.size();
            Optional<String> country = countryOf(words.subList(start, end), answered);
            while (country.isEmpty() && end > start + 1) {
                end--;
                country = countryOf(words.subList(start, end), answered);
            }
            country.ifPresent(named::add);
            if (country.isEmpty()) {
                int length = arrangementAt(words.subList(start, words.size()));
                boolean filler = FILLERS.contains(words.get(start));
                arrangement |= length > 1 || length == 1 && !filler;
                unknown |= length == 0 && !filler;
                end = start + Math.max(length, 1);
            }
            start = end;
        }
        return new Words(named, unknown || arrangement && named.isEmpty());
    }

    private static Optional<String> countryOf(List<String> words, Set<String> answered) {
        String phrase = String.join(" ", words);
        return CountryNames.codeOf(phrase)
                .or(() -> Optional.ofNullable(ALIASES.get(phrase)))
                .or(() -> answered.stream()
                        .filter(code -> code.equalsIgnoreCase(phrase))
                        .findFirst());
    }

    /**
     * @param countries the countries named
     * @param unknown   whether a word is left that is neither a country nor a filler
     */
    private record Words(Set<String> countries, boolean unknown) {}
}
