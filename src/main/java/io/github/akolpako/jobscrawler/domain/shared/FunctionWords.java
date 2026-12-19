package io.github.akolpako.jobscrawler.domain.shared;

import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;

/** The function words of languages, which every text has whatever its trade, and how a text is counted by them. */
public final class FunctionWords {

    public static final Map<String, Set<String>> BY_LANGUAGE = Map.of(
            "en", Set.of("the", "and", "of", "to", "in", "for", "with", "on", "at", "from", "by", "as", "an", "is"),
            "de",
                    Set.of(
                            "der", "die", "das", "und", "mit", "für", "von", "im", "zu", "den", "auf", "bei", "ist",
                            "ein"),
            "fr", Set.of("le", "la", "les", "et", "des", "du", "pour", "avec", "dans", "une", "sur", "au", "aux", "en"),
            "it", Set.of("il", "di", "che", "e", "della", "per", "con", "nel", "una", "delle", "dei", "gli", "alla"));

    private static final Pattern NOT_A_LETTER = Pattern.compile("[^\\p{L}]+");

    private FunctionWords() {}

    /** The words of {@code text}, lower case. */
    public static List<String> words(String text) {
        return Arrays.stream(NOT_A_LETTER.split(text.toLowerCase(Locale.ROOT)))
                .filter(word -> !word.isEmpty())
                .toList();
    }

    public static long hits(List<String> words, Set<String> functionWords) {
        return words.stream().filter(functionWords::contains).count();
    }
}
