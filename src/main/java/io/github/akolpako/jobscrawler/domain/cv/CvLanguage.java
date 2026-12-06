package io.github.akolpako.jobscrawler.domain.cv;

import java.util.Comparator;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;
import org.jspecify.annotations.Nullable;

/** Tells the language of a CV by its function words, which every text has whatever its trade. */
public final class CvLanguage {

    /** Fewer hits than this say nothing. */
    private static final int MIN_HITS = 5;

    private static final Pattern WORD = Pattern.compile("[^\\p{L}]+");

    private static final Map<String, Set<String>> FUNCTION_WORDS = Map.of(
            "en", Set.of("the", "and", "of", "to", "in", "for", "with", "on", "at", "from", "by", "as", "an", "is"),
            "de",
                    Set.of(
                            "der", "die", "das", "und", "mit", "für", "von", "im", "zu", "den", "auf", "bei", "ist",
                            "ein"),
            "fr", Set.of("le", "la", "les", "et", "des", "du", "pour", "avec", "dans", "une", "sur", "au", "aux", "en"),
            "it", Set.of("il", "di", "che", "e", "della", "per", "con", "nel", "una", "delle", "dei", "gli", "alla"));

    private CvLanguage() {}

    /** {@code en}, {@code de}, {@code fr} or {@code it}; {@code null} when the text says too little. */
    public static @Nullable String of(String text) {
        String[] words = WORD.split(text.toLowerCase(Locale.ROOT));
        return FUNCTION_WORDS.entrySet().stream()
                .map(entry -> Map.entry(entry.getKey(), hits(words, entry.getValue())))
                .filter(entry -> entry.getValue() >= MIN_HITS)
                .max(Comparator.comparingLong(Map.Entry::getValue))
                .map(Map.Entry::getKey)
                .orElse(null);
    }

    private static long hits(String[] words, Set<String> functionWords) {
        long count = 0;
        for (String word : words) {
            if (functionWords.contains(word)) {
                count++;
            }
        }
        return count;
    }
}
