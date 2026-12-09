package io.github.akolpako.jobscrawler.domain.onboarding;

import io.github.akolpako.jobscrawler.domain.config.TitleRules;
import io.github.akolpako.jobscrawler.domain.duplicate.DuplicateWords;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.Currency;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Stream;

/**
 * What depends on a country rather than on the person: its zone, currency, languages, the words the onboarding
 * offers in them and the forms of its company names. A preset is part of the build, so a broken one is a fault of the
 * server: the checks throw {@link IllegalArgumentException} or the refusal of the rule they apply.
 *
 * @param code                 ISO 3166 alpha-2
 * @param zone                 IANA zone, for a schedule whose browser gave none
 * @param currency             ISO 4217, of the sums the user writes
 * @param languages            ISO 639-1, the most spoken first
 * @param searchWords          keywords in the languages of the country
 * @param passWords            pass words of the title filter in those languages
 * @param levelFailWords       fail words of the title filter that say a level
 * @param firstFail            the fail words chosen from the start, a subset of {@code levelFailWords}
 * @param companySuffixes      every legal form of a company of the country, {@code Ltd} and {@code Inc} included
 * @param dedupLevelWords      level words added to the defaults of the duplicate check
 * @param dedupReferenceLabels reference labels added to those defaults
 */
public record CountryPreset(
        String code,
        String zone,
        String currency,
        List<String> languages,
        List<String> searchWords,
        List<String> passWords,
        List<String> levelFailWords,
        List<String> firstFail,
        List<String> companySuffixes,
        List<String> dedupLevelWords,
        List<String> dedupReferenceLabels) {

    private static final Set<String> ISO_COUNTRIES = Set.of(Locale.getISOCountries());
    private static final Set<String> ISO_LANGUAGES = Set.of(Locale.getISOLanguages());

    public CountryPreset {
        Objects.requireNonNull(code, "code");
        if (!ISO_COUNTRIES.contains(code)) {
            throw new IllegalArgumentException("Not an ISO 3166 country code: " + code);
        }
        ZoneId.of(Objects.requireNonNull(zone, "zone"));
        Currency.getInstance(Objects.requireNonNull(currency, "currency"));
        languages = words(languages, "languages");
        languages.stream()
                .filter(language -> !ISO_LANGUAGES.contains(language))
                .findFirst()
                .ifPresent(language -> {
                    throw new IllegalArgumentException("Not an ISO 639-1 language: " + language);
                });
        searchWords = words(searchWords, "searchWords");
        passWords = words(passWords, "passWords");
        levelFailWords = words(levelFailWords, "levelFailWords");
        firstFail = words(firstFail, "firstFail");
        if (!levelFailWords.containsAll(firstFail)) {
            throw new IllegalArgumentException("firstFail must be levelFailWords: " + firstFail);
        }
        new TitleRules(passWords, levelFailWords, List.of());
        companySuffixes = words(companySuffixes, "companySuffixes");
        if (companySuffixes.isEmpty()) {
            throw new IllegalArgumentException("companySuffixes must not be empty");
        }
        dedupLevelWords = words(dedupLevelWords, "dedupLevelWords");
        dedupReferenceLabels = words(dedupReferenceLabels, "dedupReferenceLabels");
        new DuplicateWords(dedupLevelWords, dedupReferenceLabels);
    }

    /**
     * Merges the presets in the order of their codes: each list keeps the first spelling of a word repeated without
     * case, the duplicate words are added to the defaults, and the zone is that of the first country.
     *
     * @return empty when there are no presets
     */
    public static Optional<PresetMerge> merge(Collection<CountryPreset> presets) {
        List<CountryPreset> byCode = presets.stream()
                .sorted(Comparator.comparing(CountryPreset::code))
                .toList();
        if (byCode.isEmpty()) {
            return Optional.empty();
        }
        DuplicateWords defaults = DuplicateWords.defaults();
        return Optional.of(new PresetMerge(
                ZoneId.of(byCode.getFirst().zone()),
                union(Stream.of(), byCode, CountryPreset::companySuffixes),
                new DuplicateWords(
                        union(defaults.levelWords().stream(), byCode, CountryPreset::dedupLevelWords),
                        union(defaults.referenceLabels().stream(), byCode, CountryPreset::dedupReferenceLabels))));
    }

    private static List<String> union(
            Stream<String> first, List<CountryPreset> presets, Function<CountryPreset, List<String>> words) {
        Set<String> seen = new HashSet<>();
        return Stream.concat(first, presets.stream().flatMap(preset -> words.apply(preset).stream()))
                .filter(word -> seen.add(word.toLowerCase(Locale.ROOT)))
                .toList();
    }

    private static List<String> words(List<String> given, String name) {
        Objects.requireNonNull(given, name);
        Set<String> seen = new HashSet<>();
        List<String> words = new ArrayList<>();
        for (String word : given) {
            if (word == null || word.isBlank()) {
                throw new IllegalArgumentException(name + " must not have blank entries");
            }
            if (!seen.add(word.toLowerCase(Locale.ROOT))) {
                throw new IllegalArgumentException(name + " repeats " + word);
            }
            words.add(word);
        }
        return List.copyOf(words);
    }
}
