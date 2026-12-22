package io.github.akolpako.jobscrawler.domain.place;

import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

/**
 * Tells whether a spelling names a country and nothing else, so that a country may be its place:
 * {@code Switzerland (General)} does, {@code Zürich, Switzerland} does not. The words of its {@link PlaceKey} are
 * matched, the longest names first, to the countries, the codes of the countries answered and words that name no
 * place. A word left over may be a town the server does not know, so no list of towns is needed. Another country's
 * code stays such a word: {@code AG} after a town is a canton, not Antigua.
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

    private static Words read(String spelling, Set<String> answered) {
        List<String> words =
                PlaceKey.of(spelling).map(key -> Arrays.asList(key.split(" "))).orElse(List.of());
        Set<String> named = new HashSet<>();
        boolean unknown = false;
        int start = 0;
        while (start < words.size()) {
            int end = words.size();
            Optional<String> country = countryOf(words.subList(start, end), answered);
            while (country.isEmpty() && end > start + 1) {
                end--;
                country = countryOf(words.subList(start, end), answered);
            }
            country.ifPresent(named::add);
            unknown |= country.isEmpty() && !FILLERS.contains(words.get(start));
            start = end;
        }
        return new Words(named, unknown);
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
